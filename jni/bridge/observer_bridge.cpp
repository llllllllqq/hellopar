// SPDX-License-Identifier: GPL-2.0-or-later
#include "observer_bridge.h"

#include <stdexcept>

namespace {

jbyteArray ToByteArray(JNIEnv *env, const std::string &value) {
  const auto size = static_cast<jsize>(value.size());
  jbyteArray array = env->NewByteArray(size);
  if (array != nullptr && size > 0) {
    env->SetByteArrayRegion(array, 0, size,
                            reinterpret_cast<const jbyte *>(value.data()));
  }
  return array;
}

}  // namespace

ObserverBridge::ObserverBridge(JNIEnv *env, jobject callback) {
  if (env->GetJavaVM(&vm_) != JNI_OK || vm_ == nullptr) {
    throw std::runtime_error("GetJavaVM failed");
  }
  callback_ = env->NewGlobalRef(callback);
  if (callback_ == nullptr) {
    throw std::runtime_error("NewGlobalRef failed");
  }

  jclass cls = env->GetObjectClass(callback_);
  on_set_info_ = env->GetMethodID(cls, "onSetInfo", "(JIIIJ[B)V");
  on_progress_ = env->GetMethodID(cls, "onProgress", "(II)V");
  on_file_started_ = env->GetMethodID(cls, "onFileStarted", "(I[B)V");
  on_file_done_ = env->GetMethodID(cls, "onFileDone", "(I[B[BZZII)V");
  on_verify_result_ = env->GetMethodID(cls, "onVerifyResult", "(IIIIIII)V");
  on_backup_file_ = env->GetMethodID(cls, "onBackupFile", "([B)V");
  on_error_ = env->GetMethodID(cls, "onError", "(I[B[B)V");
  on_warning_ = env->GetMethodID(cls, "onWarning", "(I[B[B)V");
  on_detail_ = env->GetMethodID(cls, "onDetail", "(I[B)V");
  env->DeleteLocalRef(cls);

  if (env->ExceptionCheck()) {
    env->ExceptionClear();
    throw std::runtime_error("NativeCallback methods are missing");
  }
  if (on_set_info_ == nullptr || on_progress_ == nullptr ||
      on_file_started_ == nullptr || on_file_done_ == nullptr ||
      on_verify_result_ == nullptr || on_backup_file_ == nullptr ||
      on_error_ == nullptr || on_warning_ == nullptr || on_detail_ == nullptr) {
    throw std::runtime_error("NativeCallback method lookup failed");
  }
}

ObserverBridge::~ObserverBridge() {
  if (vm_ == nullptr || callback_ == nullptr) {
    return;
  }
  JNIEnv *env = nullptr;
  bool attached = false;
  if (vm_->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) ==
      JNI_EDETACHED) {
    if (vm_->AttachCurrentThread(&env, nullptr) != JNI_OK) {
      return;
    }
    attached = true;
  }
  if (env != nullptr) {
    env->DeleteGlobalRef(callback_);
  }
  if (attached) {
    vm_->DetachCurrentThread();
  }
}

void ObserverBridge::OnSetInfo(const par2::Par2SetInfo &info) {
  WithEnv([&](JNIEnv *env) {
    jbyteArray creator = ToByteArray(env, info.creator);
    env->CallVoidMethod(
        callback_, on_set_info_, static_cast<jlong>(info.blocksize),
        static_cast<jint>(info.datablockcount),
        static_cast<jint>(info.recoveryblockcount),
        static_cast<jint>(info.recoverablefilecount),
        static_cast<jlong>(info.datasize), creator);
    if (creator != nullptr) {
      env->DeleteLocalRef(creator);
    }
  });
}

void ObserverBridge::OnFile(par2::Phase phase, const std::string &filename) {
  WithEnv([&](JNIEnv *env) {
    jbyteArray name = ToByteArray(env, filename);
    env->CallVoidMethod(callback_, on_file_started_, static_cast<jint>(phase),
                        name);
    if (name != nullptr) {
      env->DeleteLocalRef(name);
    }
  });
}

void ObserverBridge::OnProgress(par2::Phase phase, par2::u32 permille) {
  WithEnv([&](JNIEnv *env) {
    env->CallVoidMethod(callback_, on_progress_, static_cast<jint>(phase),
                        static_cast<jint>(permille));
  });
}

void ObserverBridge::OnFileDone(par2::Phase phase,
                                const par2::Par2FileResult &result) {
  WithEnv([&](JNIEnv *env) {
    jbyteArray name = ToByteArray(env, result.filename);
    jbyteArray local = ToByteArray(env, result.localfilename);
    env->CallVoidMethod(
        callback_, on_file_done_, static_cast<jint>(phase), name, local,
        static_cast<jboolean>(result.exists),
        static_cast<jboolean>(result.complete),
        static_cast<jint>(result.blocksfound),
        static_cast<jint>(result.blocksneeded));
    if (name != nullptr) {
      env->DeleteLocalRef(name);
    }
    if (local != nullptr) {
      env->DeleteLocalRef(local);
    }
  });
}

void ObserverBridge::OnError(const par2::Par2Error &error) {
  WithEnv([&](JNIEnv *env) {
    jbyteArray message = ToByteArray(env, error.message);
    jbyteArray filename = ToByteArray(env, error.filename);
    env->CallVoidMethod(callback_, on_error_, static_cast<jint>(error.code),
                        message, filename);
    if (message != nullptr) {
      env->DeleteLocalRef(message);
    }
    if (filename != nullptr) {
      env->DeleteLocalRef(filename);
    }
  });
}

void ObserverBridge::OnWarning(const par2::Par2Warning &warning) {
  WithEnv([&](JNIEnv *env) {
    jbyteArray message = ToByteArray(env, warning.message);
    jbyteArray filename = ToByteArray(env, warning.filename);
    env->CallVoidMethod(callback_, on_warning_,
                        static_cast<jint>(warning.code), message, filename);
    if (message != nullptr) {
      env->DeleteLocalRef(message);
    }
    if (filename != nullptr) {
      env->DeleteLocalRef(filename);
    }
  });
}

void ObserverBridge::OnDetail(par2::Verbosity verbosity,
                              const std::string &text) {
  WithEnv([&](JNIEnv *env) {
    jbyteArray value = ToByteArray(env, text);
    env->CallVoidMethod(callback_, on_detail_, static_cast<jint>(verbosity),
                        value);
    if (value != nullptr) {
      env->DeleteLocalRef(value);
    }
  });
}

void ObserverBridge::EmitVerifyResult(const par2::Par2VerifyResult &result) {
  WithEnv([&](JNIEnv *env) {
    env->CallVoidMethod(
        callback_, on_verify_result_, static_cast<jint>(result.completefilecount),
        static_cast<jint>(result.renamedfilecount),
        static_cast<jint>(result.damagedfilecount),
        static_cast<jint>(result.missingfilecount),
        static_cast<jint>(result.availableblockcount),
        static_cast<jint>(result.missingblockcount),
        static_cast<jint>(result.recoveryblockcount));
  });
}

void ObserverBridge::EmitBackupFile(const std::string &path) {
  WithEnv([&](JNIEnv *env) {
    jbyteArray value = ToByteArray(env, path);
    env->CallVoidMethod(callback_, on_backup_file_, value);
    if (value != nullptr) {
      env->DeleteLocalRef(value);
    }
  });
}
