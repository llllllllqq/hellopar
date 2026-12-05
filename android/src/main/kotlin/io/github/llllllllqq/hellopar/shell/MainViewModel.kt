// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.llllllllqq.hellopar.shell

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.llllllllqq.hellopar.domain.CreateRequest
import io.github.llllllllqq.hellopar.domain.EngineEvent
import io.github.llllllllqq.hellopar.domain.OpResult
import io.github.llllllllqq.hellopar.domain.Par2Engine
import io.github.llllllllqq.hellopar.domain.RepairRequest
import io.github.llllllllqq.hellopar.domain.VerifyRequest
import io.github.llllllllqq.hellopar.domain.VerifySummary
import io.github.llllllllqq.hellopar.native.NativePar2Engine
import io.github.llllllllqq.hellopar.storage.DemoWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val busy: Boolean = false,
    val prepared: Boolean = false,
    val hasPar2: Boolean = false,
    val phase: String = "idle",
    val percent: Int = 0,
    val logs: List<String> = emptyList(),
    val result: String = "",
    val summary: String = "",
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val workspace = DemoWorkspace(application)
    private val engine: Par2Engine = NativePar2Engine()
    private val _state = MutableStateFlow(
        UiState(
            prepared = workspace.hasData(),
            hasPar2 = workspace.hasParFiles(),
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var operation: Job? = null

    fun prepareDemo() {
        if (_state.value.busy) return
        operation = viewModelScope.launch {
            _state.update { it.copy(busy = true, result = "", percent = 0, phase = "preparing") }
            appendLog("▶ prepare 64 MB demo")
            val outcome = try {
                withContext(Dispatchers.IO) {
                    val file = workspace.prepare(64)
                    OpResult.Success("prepared ${file.length() / (1024 * 1024)} MB at ${file.name}")
                }
            } catch (t: Throwable) {
                OpResult.Failure(-2, t.message ?: "prepare failed")
            }
            finish(outcome)
        }
    }

    fun create() {
        if (!_state.value.prepared) return
        runOperation("create") {
            withContext(Dispatchers.IO) { workspace.deleteParFiles() }
            engine.create(
                CreateRequest(
                    basePath = workspace.directory.absolutePath,
                    sourceFiles = listOf(workspace.dataFile.absolutePath),
                    parFile = workspace.parFile.absolutePath,
                    sourceBlockCount = 2000,
                    redundancyPercent = 10,
                    memoryLimitMb = 256,
                ),
            ) { handle(it) }
        }
    }

    fun verify() {
        if (!_state.value.hasPar2) return
        runOperation("verify") {
            engine.verify(
                VerifyRequest(
                    basePath = workspace.directory.absolutePath,
                    parFile = workspace.parFile.absolutePath,
                    memoryLimitMb = 256,
                ),
            ) { handle(it) }
        }
    }

    fun corrupt() {
        if (!_state.value.hasPar2) return
        runOperation("corrupt") {
            withContext(Dispatchers.IO) {
                val offset = workspace.corrupt()
                OpResult.Success("corrupted one byte at offset $offset")
            }
        }
    }

    fun repair() {
        if (!_state.value.hasPar2) return
        runOperation("repair") {
            engine.repair(
                RepairRequest(
                    basePath = workspace.directory.absolutePath,
                    parFile = workspace.parFile.absolutePath,
                    memoryLimitMb = 256,
                    verifyAfter = true,
                ),
            ) { handle(it) }
        }
    }

    fun cancel() {
        if (!_state.value.busy) return
        appendLog("… cancel requested")
        _state.update { it.copy(phase = "cancelling") }
        engine.cancel()
    }

    override fun onCleared() {
        engine.cancel()
        super.onCleared()
    }

    private fun runOperation(label: String, block: suspend () -> OpResult) {
        if (_state.value.busy) return
        operation = viewModelScope.launch {
            _state.update {
                it.copy(
                    busy = true,
                    result = "",
                    summary = "",
                    percent = 0,
                    phase = "starting",
                )
            }
            appendLog("▶ $label")
            val outcome = try {
                block()
            } catch (t: Throwable) {
                OpResult.Failure(-2, t.message ?: t::class.simpleName.orEmpty())
            }
            finish(outcome)
        }
    }

    private fun finish(outcome: OpResult) {
        val result = describe(outcome)
        _state.update {
            it.copy(
                busy = false,
                prepared = workspace.hasData(),
                hasPar2 = workspace.hasParFiles(),
                result = result,
                phase = if (outcome is OpResult.Success) "done" else "idle",
            )
        }
        appendLog("■ $result")
    }

    private fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.SetInfo -> {
                val text = "set: ${event.dataBlocks} data blocks, " +
                    "${event.recoveryBlocks} recovery blocks, " +
                    "${event.recoverableFiles} file(s), " +
                    "${event.blockSize} B/block, ${event.creator}"
                _state.update { it.copy(summary = text) }
                appendLog(text)
            }

            is EngineEvent.Progress -> {
                _state.update {
                    it.copy(
                        phase = event.phase.label,
                        percent = (event.permille / 10).coerceIn(0, 100),
                    )
                }
            }

            is EngineEvent.FileStarted -> {
                appendLog("  … ${event.phase.label}: ${event.name}")
            }

            is EngineEvent.FileDone -> {
                val state = if (event.complete) "complete" else "incomplete"
                appendLog(
                    "  ${event.phase.label}: ${event.name} $state " +
                        "(${event.blocksFound}/${event.blocksNeeded} blocks)",
                )
            }

            is EngineEvent.Verified -> {
                val text = summaryText(event.summary)
                _state.update { it.copy(summary = text) }
                appendLog(text)
            }

            is EngineEvent.BackupFile -> appendLog("  backup: ${event.path}")

            is EngineEvent.Warning -> {
                appendLog("  warning ${event.code}: ${event.message} ${event.filename}")
            }

            is EngineEvent.Error -> {
                appendLog("  error ${event.code}: ${event.message} ${event.filename}")
            }

            is EngineEvent.Detail -> {
                if (event.verbosity > 0) appendLog("  ${event.text}")
            }
        }
    }

    private fun describe(result: OpResult): String = when (result) {
        is OpResult.Success -> "OK: ${result.message}"
        is OpResult.NeedsRepair -> "needs repair: ${summaryText(result.summary)}"
        is OpResult.Failure -> "failed: ${result.message} (code ${result.code})"
        OpResult.Cancelled -> "cancelled"
    }

    private fun summaryText(summary: VerifySummary): String =
        "complete=${summary.completeFiles} renamed=${summary.renamedFiles} " +
            "damaged=${summary.damagedFiles} missing=${summary.missingFiles} " +
            "blocks=${summary.availableBlocks} missingBlocks=${summary.missingBlocks} " +
            "recovery=${summary.recoveryBlocks}"

    private fun appendLog(line: String) {
        _state.update { it.copy(logs = (it.logs + line).takeLast(200)) }
    }
}
