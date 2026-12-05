// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.llllllllqq.hellopar.native

/**
 * The JNI surface. M0 only proves that libpar2jni loads; operation handles and
 * observer callbacks arrive in M1.
 */
object Par2Native {
    init {
        System.loadLibrary("par2jni")
    }

    private external fun nativeVersion(): String

    fun version(): String = nativeVersion()
}
