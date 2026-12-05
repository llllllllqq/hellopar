// SPDX-License-Identifier: GPL-2.0-or-later
#include <jni.h>

#include <par2/libpar2.h>
#include <par2/version.h>

#include <string>

// M0 only proves that the JNI library links and that libpar2's public headers
// are reachable. Handles, observers and cancellation arrive in M1.
static_assert(par2::eSuccess == 0, "libpar2 result ABI changed");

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
