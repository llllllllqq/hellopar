// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.llllllllqq.hellopar

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.llllllllqq.hellopar.domain.CreateRequest
import io.github.llllllllqq.hellopar.domain.EngineEvent
import io.github.llllllllqq.hellopar.domain.OpResult
import io.github.llllllllqq.hellopar.domain.Par2Engine
import io.github.llllllllqq.hellopar.domain.RepairRequest
import io.github.llllllllqq.hellopar.domain.VerifyRequest
import io.github.llllllllqq.hellopar.native.NativePar2Engine
import io.github.llllllllqq.hellopar.storage.DemoWorkspace
import java.io.File
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * M1 end-to-end: create a 10% parity set for a 64 MB file, verify it, flip one
 * byte, verify the damage, repair it, verify again and compare SHA-256.
 */
@RunWith(AndroidJUnit4::class)
class Par2EngineInstrumentedTest {

    private lateinit var context: Context
    private lateinit var workspace: DemoWorkspace
    private lateinit var engine: Par2Engine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        workspace = DemoWorkspace(context)
        engine = NativePar2Engine()
        File(context.filesDir, "e2e").deleteRecursively()
    }

    @Test(timeout = 600_000)
    fun createVerifyCorruptRepair() = runBlocking {
        workspace.prepare(64)
        workspace.deleteParFiles()
        val originalHash = workspace.sha256()
        val events = Collections.synchronizedList(mutableListOf<EngineEvent>())

        val created = engine.create(
            CreateRequest(
                basePath = workspace.directory.absolutePath,
                sourceFiles = listOf(workspace.dataFile.absolutePath),
                parFile = workspace.parFile.absolutePath,
                sourceBlockCount = 2000,
                redundancyPercent = 10,
                memoryLimitMb = 256,
            ),
        ) { events += it }
        assertTrue("create failed: $created", created is OpResult.Success)
        assertTrue("no .par2 files written", workspace.parFiles().isNotEmpty())

        val verified = engine.verify(
            VerifyRequest(
                basePath = workspace.directory.absolutePath,
                parFile = workspace.parFile.absolutePath,
                memoryLimitMb = 256,
            ),
        ) { events += it }
        assertTrue("clean verify failed: $verified", verified is OpResult.Success)

        workspace.corrupt()

        val damaged = engine.verify(
            VerifyRequest(
                basePath = workspace.directory.absolutePath,
                parFile = workspace.parFile.absolutePath,
                memoryLimitMb = 256,
            ),
        ) { events += it }
        assertTrue("expected NeedsRepair, was $damaged", damaged is OpResult.NeedsRepair)

        val repaired = engine.repair(
            RepairRequest(
                basePath = workspace.directory.absolutePath,
                parFile = workspace.parFile.absolutePath,
                memoryLimitMb = 256,
                verifyAfter = true,
            ),
        ) { events += it }
        assertTrue("repair failed: $repaired", repaired is OpResult.Success)
        assertEquals("repaired data does not match the original", originalHash, workspace.sha256())

        val verifiedAgain = engine.verify(
            VerifyRequest(
                basePath = workspace.directory.absolutePath,
                parFile = workspace.parFile.absolutePath,
                memoryLimitMb = 256,
            ),
        ) { events += it }
        assertTrue("post-repair verify failed: $verifiedAgain", verifiedAgain is OpResult.Success)

        copyArtifacts(events)
    }


    @Test(timeout = 600_000)
    fun cancelCreateLeavesNoPar2() = runBlocking {
        workspace.prepare(64)
        workspace.deleteParFiles()
        val started = CompletableDeferred<Unit>()

        val job = async(Dispatchers.Default) {
            engine.create(
                CreateRequest(
                    basePath = workspace.directory.absolutePath,
                    sourceFiles = listOf(workspace.dataFile.absolutePath),
                    parFile = workspace.parFile.absolutePath,
                    sourceBlockCount = 2000,
                    redundancyPercent = 10,
                    memoryLimitMb = 256,
                ),
            ) {
                if (!started.isCompleted) started.complete(Unit)
            }
        }

        withTimeout(60_000) { started.await() }
        engine.cancel()
        val result = job.await()
        assertTrue("expected Cancelled, was $result", result is OpResult.Cancelled)
        assertTrue(
            "cancel left PAR2 files: ${workspace.parFiles()}",
            workspace.parFiles().isEmpty(),
        )
    }

    private fun copyArtifacts(events: List<EngineEvent>) {
        val target = File(context.filesDir, "e2e")
        target.deleteRecursively()
        target.mkdirs()
        workspace.dataFile.copyTo(File(target, "data.bin"), overwrite = true)
        workspace.parFiles().forEach { par2 ->
            par2.copyTo(File(target, par2.name), overwrite = true)
        }
        File(target, "result.txt").writeText(
            buildString {
                appendLine("original/after sha256 = ${workspace.sha256()}")
                appendLine("par2 files = ${workspace.parFiles().joinToString { it.name }}")
                appendLine("events = ${events.size}")
                appendLine(events.takeLast(80).joinToString("\n"))
            },
        )
    }
}
