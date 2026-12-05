// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.llllllllqq.hellopar.native

import io.github.llllllllqq.hellopar.domain.CreateRequest
import io.github.llllllllqq.hellopar.domain.EngineEvent
import io.github.llllllllqq.hellopar.domain.OpResult
import io.github.llllllllqq.hellopar.domain.Par2Engine
import io.github.llllllllqq.hellopar.domain.Phase
import io.github.llllllllqq.hellopar.domain.RepairRequest
import io.github.llllllllqq.hellopar.domain.VerifyRequest
import io.github.llllllllqq.hellopar.domain.VerifySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Blocking JNI calls on Dispatchers.IO. libpar2 invokes the observer from
 * worker threads; [EventCallback] only forwards immutable events and keeps the
 * last error/summary for the final result.
 */
class NativePar2Engine : Par2Engine {

    override suspend fun create(
        request: CreateRequest,
        onEvent: (EngineEvent) -> Unit,
    ): OpResult = withContext(Dispatchers.IO) {
        val callback = EventCallback(onEvent)
        val code = Par2Native.create(
            basePath = request.basePath,
            sourceFiles = request.sourceFiles.toTypedArray(),
            parFile = request.parFile,
            sourceBlockCount = request.sourceBlockCount,
            redundancyPercent = request.redundancyPercent,
            memoryLimitMb = request.memoryLimitMb,
            callback = callback,
        )
        callback.toResult(code)
    }

    override suspend fun verify(
        request: VerifyRequest,
        onEvent: (EngineEvent) -> Unit,
    ): OpResult = withContext(Dispatchers.IO) {
        val callback = EventCallback(onEvent)
        val code = Par2Native.verify(
            basePath = request.basePath,
            parFile = request.parFile,
            memoryLimitMb = request.memoryLimitMb,
            callback = callback,
        )
        callback.toResult(code)
    }

    override suspend fun repair(
        request: RepairRequest,
        onEvent: (EngineEvent) -> Unit,
    ): OpResult = withContext(Dispatchers.IO) {
        val callback = EventCallback(onEvent)
        val code = Par2Native.repair(
            basePath = request.basePath,
            parFile = request.parFile,
            memoryLimitMb = request.memoryLimitMb,
            verifyAfter = request.verifyAfter,
            callback = callback,
        )
        callback.toResult(code)
    }

    override fun cancel() {
        Par2Native.cancel()
    }
}

private class EventCallback(
    private val onEvent: (EngineEvent) -> Unit,
) : NativeCallback {

    @Volatile
    private var lastError: EngineEvent.Error? = null

    @Volatile
    private var summary: VerifySummary? = null

    override fun onSetInfo(
        blockSize: Long,
        dataBlocks: Int,
        recoveryBlocks: Int,
        recoverableFiles: Int,
        dataSize: Long,
        creator: ByteArray,
    ) {
        onEvent(
            EngineEvent.SetInfo(
                blockSize = blockSize,
                dataBlocks = dataBlocks,
                recoveryBlocks = recoveryBlocks,
                recoverableFiles = recoverableFiles,
                dataSize = dataSize,
                creator = creator.decode(),
            ),
        )
    }

    override fun onProgress(phase: Int, permille: Int) {
        onEvent(EngineEvent.Progress(Phase.fromCode(phase), permille))
    }

    override fun onFileStarted(phase: Int, name: ByteArray) {
        onEvent(EngineEvent.FileStarted(Phase.fromCode(phase), name.decode()))
    }

    override fun onFileDone(
        phase: Int,
        name: ByteArray,
        localName: ByteArray,
        exists: Boolean,
        complete: Boolean,
        blocksFound: Int,
        blocksNeeded: Int,
    ) {
        onEvent(
            EngineEvent.FileDone(
                phase = Phase.fromCode(phase),
                name = name.decode(),
                localName = localName.decode(),
                exists = exists,
                complete = complete,
                blocksFound = blocksFound,
                blocksNeeded = blocksNeeded,
            ),
        )
    }

    override fun onVerifyResult(
        complete: Int,
        renamed: Int,
        damaged: Int,
        missing: Int,
        availableBlocks: Int,
        missingBlocks: Int,
        recoveryBlocks: Int,
    ) {
        val value = VerifySummary(
            completeFiles = complete,
            renamedFiles = renamed,
            damagedFiles = damaged,
            missingFiles = missing,
            availableBlocks = availableBlocks,
            missingBlocks = missingBlocks,
            recoveryBlocks = recoveryBlocks,
        )
        summary = value
        onEvent(EngineEvent.Verified(value))
    }

    override fun onBackupFile(path: ByteArray) {
        onEvent(EngineEvent.BackupFile(path.decode()))
    }

    override fun onError(code: Int, message: ByteArray, filename: ByteArray) {
        val error = EngineEvent.Error(code, message.decode(), filename.decode())
        lastError = error
        onEvent(error)
    }

    override fun onWarning(code: Int, message: ByteArray, filename: ByteArray) {
        onEvent(EngineEvent.Warning(code, message.decode(), filename.decode()))
    }

    override fun onDetail(verbosity: Int, text: ByteArray) {
        onEvent(EngineEvent.Detail(verbosity, text.decode()))
    }

    fun toResult(code: Int): OpResult = when (code) {
        0 -> OpResult.Success("success")
        1 -> {
            val current = summary
            if (current != null) {
                OpResult.NeedsRepair(current)
            } else {
                OpResult.NeedsRepair(VerifySummary(0, 0, 0, 0, 0, 0, 0))
            }
        }
        9 -> OpResult.Cancelled
        -1 -> OpResult.Failure(-1, "another operation is already running")
        else -> {
            val detail = lastError?.let { "${it.code}: ${it.message}" }
                ?: "par2 result code $code (${resultName(code)})"
            OpResult.Failure(code, detail)
        }
    }

    private fun resultName(code: Int): String = when (code) {
        2 -> "repair not possible"
        3 -> "invalid arguments"
        4 -> "insufficient critical data"
        5 -> "repair failed"
        6 -> "file I/O error"
        7 -> "logic error"
        8 -> "out of memory"
        else -> "unknown"
    }
}

private fun ByteArray.decode(): String = toString(Charsets.UTF_8)
