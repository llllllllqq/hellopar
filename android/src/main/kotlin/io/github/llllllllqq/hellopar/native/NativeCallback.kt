// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.llllllllqq.hellopar.native

/**
 * Java/Kotlin side of the par2::Par2Observer bridge.
 *
 * libpar2 calls these from worker threads, so implementations must be
 * thread-safe and must return quickly. Byte arrays are UTF-8; they are decoded
 * on the Kotlin side instead of passing JNI modified UTF-8 strings.
 */
interface NativeCallback {
    fun onSetInfo(
        blockSize: Long,
        dataBlocks: Int,
        recoveryBlocks: Int,
        recoverableFiles: Int,
        dataSize: Long,
        creator: ByteArray,
    )

    fun onProgress(phase: Int, permille: Int)

    fun onFileStarted(phase: Int, name: ByteArray)

    fun onFileDone(
        phase: Int,
        name: ByteArray,
        localName: ByteArray,
        exists: Boolean,
        complete: Boolean,
        blocksFound: Int,
        blocksNeeded: Int,
    )

    fun onVerifyResult(
        complete: Int,
        renamed: Int,
        damaged: Int,
        missing: Int,
        availableBlocks: Int,
        missingBlocks: Int,
        recoveryBlocks: Int,
    )

    fun onBackupFile(path: ByteArray)

    fun onError(code: Int, message: ByteArray, filename: ByteArray)

    fun onWarning(code: Int, message: ByteArray, filename: ByteArray)

    fun onDetail(verbosity: Int, text: ByteArray)
}
