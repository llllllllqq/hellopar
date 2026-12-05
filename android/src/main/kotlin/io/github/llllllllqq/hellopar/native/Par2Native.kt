// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.llllllllqq.hellopar.native

/**
 * The JNI surface. Exactly one operation may be active at a time; [cancel]
 * stops it from any thread. Operations block the calling thread, so callers
 * use Dispatchers.IO.
 */
object Par2Native {
    init {
        System.loadLibrary("par2jni")
    }

    private external fun nativeVersion(): String

    private external fun nativeCreate(
        basePath: String,
        sourceFiles: Array<String>,
        parFile: String,
        sourceBlockCount: Int,
        redundancyPercent: Int,
        memoryLimitMb: Int,
        callback: NativeCallback,
    ): Int

    private external fun nativeVerify(
        basePath: String,
        parFile: String,
        memoryLimitMb: Int,
        callback: NativeCallback,
    ): Int

    private external fun nativeRepair(
        basePath: String,
        parFile: String,
        memoryLimitMb: Int,
        verifyAfter: Boolean,
        callback: NativeCallback,
    ): Int

    private external fun nativeCancel()

    fun version(): String = nativeVersion()

    fun create(
        basePath: String,
        sourceFiles: Array<String>,
        parFile: String,
        sourceBlockCount: Int,
        redundancyPercent: Int,
        memoryLimitMb: Int,
        callback: NativeCallback,
    ): Int = nativeCreate(
        basePath,
        sourceFiles,
        parFile,
        sourceBlockCount,
        redundancyPercent,
        memoryLimitMb,
        callback,
    )

    fun verify(
        basePath: String,
        parFile: String,
        memoryLimitMb: Int,
        callback: NativeCallback,
    ): Int = nativeVerify(basePath, parFile, memoryLimitMb, callback)

    fun repair(
        basePath: String,
        parFile: String,
        memoryLimitMb: Int,
        verifyAfter: Boolean,
        callback: NativeCallback,
    ): Int = nativeRepair(basePath, parFile, memoryLimitMb, verifyAfter, callback)

    fun cancel() = nativeCancel()
}
