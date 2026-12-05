// SPDX-License-Identifier: GPL-2.0-or-later
#include <jni.h>

#include <par2/libpar2.h>
#include <par2/version.h>

#include <memory>
#include <mutex>
#include <string>
#include <vector>

#include "observer_bridge.h"

namespace {

constexpr jint kBusy = -1;

std::mutex g_mutex;
std::shared_ptr<par2::Par2Creator> g_creator;
std::shared_ptr<par2::Par2Verifier> g_verifier;

std::string ToString(JNIEnv *env, jstring value) {
  if (value == nullptr) {
    return {};
  }
  const char *chars = env->GetStringUTFChars(value, nullptr);
  if (chars == nullptr) {
    return {};
  }
  std::string result(chars);
  env->ReleaseStringUTFChars(value, chars);
  return result;
}

std::vector<std::string> ToStrings(JNIEnv *env, jobjectArray values) {
  std::vector<std::string> result;
  if (values == nullptr) {
    return result;
  }
  const jsize count = env->GetArrayLength(values);
  result.reserve(static_cast<size_t>(count));
  for (jsize i = 0; i < count; ++i) {
    auto *item = static_cast<jstring>(env->GetObjectArrayElement(values, i));
    result.push_back(ToString(env, item));
    if (item != nullptr) {
      env->DeleteLocalRef(item);
    }
  }
  return result;
}

jint BusyCode() { return kBusy; }

void EmitCreatorError(ObserverBridge &observer, par2::Par2Creator &creator) {
  par2::Par2Error error;
  if (creator.GetLastError(&error)) {
    observer.OnError(error);
  }
}

void EmitVerifierError(ObserverBridge &observer, par2::Par2Verifier &verifier) {
  par2::Par2Error error;
  if (verifier.GetLastError(&error)) {
    observer.OnError(error);
  }
}

void Unregister(const std::shared_ptr<par2::Par2Creator> &creator) {
  std::lock_guard<std::mutex> lock(g_mutex);
  if (g_creator == creator) {
    g_creator.reset();
  }
}

void Unregister(const std::shared_ptr<par2::Par2Verifier> &verifier) {
  std::lock_guard<std::mutex> lock(g_mutex);
  if (g_verifier == verifier) {
    g_verifier.reset();
  }
}

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_io_github_llllllllqq_hellopar_native_Par2Native_nativeVersion(
    JNIEnv *env, jobject /*thiz*/) {
  try {
    const std::string text = std::string("par2cmdline ") + PAR2_VERSION;
    return env->NewStringUTF(text.c_str());
  } catch (...) {
    return nullptr;
  }
}

extern "C" JNIEXPORT jint JNICALL
Java_io_github_llllllllqq_hellopar_native_Par2Native_nativeCreate(
    JNIEnv *env, jobject /*thiz*/, jstring base_path, jobjectArray sources,
    jstring par_file, jint source_block_count, jint redundancy_percent,
    jint memory_limit_mb, jobject callback) {
  try {
    const std::string base = ToString(env, base_path);
    const std::string par = ToString(env, par_file);
    const std::vector<std::string> files = ToStrings(env, sources);
    if (base.empty() || par.empty() || files.empty()) {
      return static_cast<jint>(par2::eInvalidCommandLineArguments);
    }

    ObserverBridge observer(env, callback);
    auto creator = std::make_shared<par2::Par2Creator>(base);
    creator->SetObserver(&observer);
    creator->SetSourceFiles(files);
    if (source_block_count > 0) {
      creator->SetSourceBlockCount(static_cast<par2::u32>(source_block_count));
    }
    if (redundancy_percent > 0) {
      creator->SetRedundancy(static_cast<par2::u32>(redundancy_percent));
    }
    if (memory_limit_mb > 0) {
      creator->SetMemoryLimit(static_cast<size_t>(memory_limit_mb) * 1024U *
                              1024U);
    }
    creator->SetVerbosity(par2::vbNone);

    {
      std::lock_guard<std::mutex> lock(g_mutex);
      if (g_creator != nullptr || g_verifier != nullptr) {
        return BusyCode();
      }
      g_creator = creator;
    }

    const par2::Result result = creator->Create(par);
    Unregister(creator);
    if (result != par2::eSuccess && result != par2::eCancelled) {
      EmitCreatorError(observer, *creator);
    }
    return static_cast<jint>(result);
  } catch (const std::exception &) {
    return static_cast<jint>(par2::eLogicError);
  } catch (...) {
    return static_cast<jint>(par2::eLogicError);
  }
}

extern "C" JNIEXPORT jint JNICALL
Java_io_github_llllllllqq_hellopar_native_Par2Native_nativeVerify(
    JNIEnv *env, jobject /*thiz*/, jstring base_path, jstring par_file,
    jint memory_limit_mb, jobject callback) {
  try {
    const std::string base = ToString(env, base_path);
    const std::string par = ToString(env, par_file);
    if (base.empty() || par.empty()) {
      return static_cast<jint>(par2::eInvalidCommandLineArguments);
    }

    ObserverBridge observer(env, callback);
    auto verifier = std::make_shared<par2::Par2Verifier>(base);
    verifier->SetObserver(&observer);
    if (memory_limit_mb > 0) {
      verifier->SetMemoryLimit(static_cast<size_t>(memory_limit_mb) * 1024U *
                               1024U);
    }
    verifier->SetVerbosity(par2::vbNone);

    {
      std::lock_guard<std::mutex> lock(g_mutex);
      if (g_creator != nullptr || g_verifier != nullptr) {
        return BusyCode();
      }
      g_verifier = verifier;
    }

    const par2::Result added = verifier->AddPar2File(par);
    if (added != par2::eSuccess) {
      Unregister(verifier);
      if (added != par2::eCancelled) {
        EmitVerifierError(observer, *verifier);
      }
      return static_cast<jint>(added);
    }

    const par2::Result result = verifier->Verify();
    par2::Par2VerifyResult summary;
    if (verifier->GetVerifyResult(&summary)) {
      observer.EmitVerifyResult(summary);
    }
    Unregister(verifier);
    if (result != par2::eSuccess && result != par2::eRepairPossible &&
        result != par2::eRepairNotPossible && result != par2::eCancelled) {
      EmitVerifierError(observer, *verifier);
    }
    return static_cast<jint>(result);
  } catch (const std::exception &) {
    return static_cast<jint>(par2::eLogicError);
  } catch (...) {
    return static_cast<jint>(par2::eLogicError);
  }
}

extern "C" JNIEXPORT jint JNICALL
Java_io_github_llllllllqq_hellopar_native_Par2Native_nativeRepair(
    JNIEnv *env, jobject /*thiz*/, jstring base_path, jstring par_file,
    jint memory_limit_mb, jboolean verify_after, jobject callback) {
  try {
    const std::string base = ToString(env, base_path);
    const std::string par = ToString(env, par_file);
    if (base.empty() || par.empty()) {
      return static_cast<jint>(par2::eInvalidCommandLineArguments);
    }

    ObserverBridge observer(env, callback);
    auto verifier = std::make_shared<par2::Par2Verifier>(base);
    verifier->SetObserver(&observer);
    if (memory_limit_mb > 0) {
      verifier->SetMemoryLimit(static_cast<size_t>(memory_limit_mb) * 1024U *
                               1024U);
    }
    verifier->SetVerbosity(par2::vbNone);

    {
      std::lock_guard<std::mutex> lock(g_mutex);
      if (g_creator != nullptr || g_verifier != nullptr) {
        return BusyCode();
      }
      g_verifier = verifier;
    }

    const par2::Result added = verifier->AddPar2File(par);
    if (added != par2::eSuccess) {
      Unregister(verifier);
      if (added != par2::eCancelled) {
        EmitVerifierError(observer, *verifier);
      }
      return static_cast<jint>(added);
    }

    const par2::Result verified = verifier->Verify();
    if (verified != par2::eRepairPossible) {
      Unregister(verifier);
      if (verified != par2::eSuccess && verified != par2::eCancelled) {
        EmitVerifierError(observer, *verifier);
      }
      return static_cast<jint>(verified);
    }

    const par2::Result repaired = verifier->Repair(verify_after == JNI_TRUE);
    par2::Par2VerifyResult summary;
    if (verifier->GetVerifyResult(&summary)) {
      observer.EmitVerifyResult(summary);
    }
    for (const std::string &backup : verifier->GetBackupFiles()) {
      observer.EmitBackupFile(backup);
    }
    Unregister(verifier);
    if (repaired != par2::eSuccess && repaired != par2::eCancelled) {
      EmitVerifierError(observer, *verifier);
    }
    return static_cast<jint>(repaired);
  } catch (const std::exception &) {
    return static_cast<jint>(par2::eLogicError);
  } catch (...) {
    return static_cast<jint>(par2::eLogicError);
  }
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_llllllllqq_hellopar_native_Par2Native_nativeCancel(
    JNIEnv * /*env*/, jobject /*thiz*/) {
  std::shared_ptr<par2::Par2Creator> creator;
  std::shared_ptr<par2::Par2Verifier> verifier;
  {
    std::lock_guard<std::mutex> lock(g_mutex);
    creator = g_creator;
    verifier = g_verifier;
  }
  if (creator != nullptr) {
    creator->Cancel();
  }
  if (verifier != nullptr) {
    verifier->Cancel();
  }
}
