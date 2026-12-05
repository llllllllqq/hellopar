// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.llllllllqq.hellopar.storage

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Random

/**
 * M1's app-private demo set. M2 replaces the picker/workspace with real storage;
 * this class stays useful as the instrumentation fixture.
 */
class DemoWorkspace(context: Context) {
    private val appContext = context.applicationContext

    val directory: File = File(appContext.filesDir, "demo")
    val dataFile: File = File(directory, "data.bin")
    val parFile: File = File(directory, "data.par2")

    fun hasData(): Boolean = dataFile.isFile && dataFile.length() > 0

    fun hasParFiles(): Boolean = parFiles().isNotEmpty()

    fun parFiles(): List<File> =
        directory.listFiles { file -> file.isFile && file.name.endsWith(".par2") }
            ?.sortedBy { it.name }
            .orEmpty()

    fun prepare(sizeMb: Int = 64): File {
        directory.mkdirs()
        val expected = sizeMb.toLong() * 1024L * 1024L
        if (dataFile.isFile && dataFile.length() == expected) {
            return dataFile
        }
        RandomAccessFile(dataFile, "rw").use { file ->
            file.setLength(0)
            val random = Random(42)
            val buffer = ByteArray(1024 * 1024)
            repeat(sizeMb) {
                random.nextBytes(buffer)
                file.write(buffer)
            }
        }
        return dataFile
    }

    fun corrupt(offset: Long = 12_345L): Long {
        require(dataFile.isFile && dataFile.length() > offset) {
            "demo data is missing or shorter than $offset"
        }
        RandomAccessFile(dataFile, "rw").use { file ->
            file.seek(offset)
            val original = file.read()
            file.seek(offset)
            file.write(original xor 0xFF)
        }
        return offset
    }

    fun sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        dataFile.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun deleteParFiles() {
        parFiles().forEach { it.delete() }
    }
}
