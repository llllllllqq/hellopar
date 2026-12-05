// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.llllllllqq.hellopar.domain

/** Which step of the work a progress event belongs to (libpar2 Phase). */
enum class Phase(val code: Int, val label: String) {
    LOADING(0, "loading"),
    HASHING(1, "hashing"),
    SCANNING(2, "scanning"),
    CONSTRUCTING(3, "constructing"),
    SOLVING(4, "solving"),
    PROCESSING(5, "processing"),
    VERIFYING_REPAIR(6, "verifying repair"),
    WRITING(7, "writing"),
    UNKNOWN(-1, "working");

    companion object {
        fun fromCode(code: Int): Phase = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

sealed interface EngineEvent {
    data class SetInfo(
        val blockSize: Long,
        val dataBlocks: Int,
        val recoveryBlocks: Int,
        val recoverableFiles: Int,
        val dataSize: Long,
        val creator: String,
    ) : EngineEvent

    data class Progress(val phase: Phase, val permille: Int) : EngineEvent

    data class FileStarted(val phase: Phase, val name: String) : EngineEvent

    data class FileDone(
        val phase: Phase,
        val name: String,
        val localName: String,
        val exists: Boolean,
        val complete: Boolean,
        val blocksFound: Int,
        val blocksNeeded: Int,
    ) : EngineEvent

    data class Verified(val summary: VerifySummary) : EngineEvent

    data class BackupFile(val path: String) : EngineEvent

    data class Warning(val code: Int, val message: String, val filename: String) : EngineEvent

    data class Error(val code: Int, val message: String, val filename: String) : EngineEvent

    data class Detail(val verbosity: Int, val text: String) : EngineEvent
}

data class VerifySummary(
    val completeFiles: Int,
    val renamedFiles: Int,
    val damagedFiles: Int,
    val missingFiles: Int,
    val availableBlocks: Int,
    val missingBlocks: Int,
    val recoveryBlocks: Int,
)

data class CreateRequest(
    val basePath: String,
    val sourceFiles: List<String>,
    val parFile: String,
    val sourceBlockCount: Int = 2000,
    val redundancyPercent: Int = 10,
    val memoryLimitMb: Int = 256,
)

data class VerifyRequest(
    val basePath: String,
    val parFile: String,
    val memoryLimitMb: Int = 256,
)

data class RepairRequest(
    val basePath: String,
    val parFile: String,
    val memoryLimitMb: Int = 256,
    val verifyAfter: Boolean = true,
)

sealed interface OpResult {
    data class Success(val message: String = "ok") : OpResult
    data class NeedsRepair(val summary: VerifySummary) : OpResult
    data class Failure(val code: Int, val message: String) : OpResult
    data object Cancelled : OpResult
}
