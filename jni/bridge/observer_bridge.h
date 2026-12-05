// SPDX-License-Identifier: GPL-2.0-or-later
#ifndef HELLOPAR_OBSERVER_BRIDGE_H
#define HELLOPAR_OBSERVER_BRIDGE_H

#include <jni.h>

#include <par2/libpar2.h>

#include <string>
#include <utility>

// Bridges par2::Par2Observer callbacks to a Kotlin NativeCallback object.
//
// libpar2 calls the observer from worker threads. Each callback attaches to the
// JVM if needed, invokes the Kotlin method, clears any Java exception, and
// detaches again. The observer never lets a C++ or Java exception escape.
class ObserverBridge final : public par2::Par2Observer {
 public:
  ObserverBridge(JNIEnv *env, jobject callback);
  ~ObserverBridge() override;

  ObserverBridge(const ObserverBridge &) = delete;
  ObserverBridge &operator=(const ObserverBridge &) = delete;

  void OnSetInfo(const par2::Par2SetInfo &info) override;
  void OnFile(par2::Phase phase, const std::string &filename) override;
  void OnProgress(par2::Phase phase, par2::u32 permille) override;
  void OnFileDone(par2::Phase phase, const par2::Par2FileResult &result) override;
  void OnError(const par2::Par2Error &error) override;
  void OnWarning(const par2::Par2Warning &warning) override;
  void OnDetail(par2::Verbosity verbosity, const std::string &text) override;

  void EmitVerifyResult(const par2::Par2VerifyResult &result);
  void EmitBackupFile(const std::string &path);

 private:
  template <typename Callback>
  void WithEnv(Callback &&callback) {
    JNIEnv *env = nullptr;
    bool attached = false;
    const jint status = vm_->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6);
    if (status == JNI_EDETACHED) {
      if (vm_->AttachCurrentThread(&env, nullptr) != JNI_OK) {
        return;
      }
      attached = true;
    } else if (status != JNI_OK) {
      return;
    }

    callback(env);
    if (env->ExceptionCheck()) {
      env->ExceptionClear();
    }
    if (attached) {
      vm_->DetachCurrentThread();
    }
  }

  JavaVM *vm_ = nullptr;
  jobject callback_ = nullptr;
  jmethodID on_set_info_ = nullptr;
  jmethodID on_progress_ = nullptr;
  jmethodID on_file_started_ = nullptr;
  jmethodID on_file_done_ = nullptr;
  jmethodID on_verify_result_ = nullptr;
  jmethodID on_backup_file_ = nullptr;
  jmethodID on_error_ = nullptr;
  jmethodID on_warning_ = nullptr;
  jmethodID on_detail_ = nullptr;
};

#endif  // HELLOPAR_OBSERVER_BRIDGE_H
