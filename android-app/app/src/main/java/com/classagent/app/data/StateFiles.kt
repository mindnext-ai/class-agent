package com.classagent.app.data

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * A missing file is distinct from an unreadable file. Keep a verified previous generation
 * alongside the current one. Only an explicit user action may replace a bad primary.
 * All app entry points, including Workers, share the same in-process lock.
 */
internal class StateFiles<T>(
    private val target: File,
    private val empty: () -> T,
    private val decode: (String) -> T,
    private val encode: (T) -> String,
    private val publish: (File, File) -> Unit = { source, dest ->
        Files.move(source.toPath(), dest.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    },
) {
    private val backup = File(target.path + ".bak")
    private val pending = File(target.path + ".tmp")

    private fun freshInstall(): Boolean =
        listOf(target, backup, pending).all { Files.notExists(it.toPath()) }

    fun load(): T = synchronized(lock) {
        if (freshInstall()) empty() else decode(target.readText())
    }

    fun hasBackup(): Boolean = synchronized(lock) {
        backup.isFile || (Files.notExists(target.toPath()) && pending.isFile)
    }

    fun save(state: T): Unit = synchronized(lock) {
        val next = encode(state)
        decode(next) // Never publish a snapshot we cannot parse on restart.
        if (!freshInstall()) {
            val previous = target.readText()
            decode(previous) // Defensive even when a caller mistakenly tries saving defaults.
            if (previous == next) return@synchronized
            replace(backup, previous)
        }
        replace(target, next)
    }

    fun restoreBackup(): Unit = synchronized(lock) {
        val source = if (backup.isFile) backup else pending
        check(source == backup || Files.notExists(target.toPath()))
        val previous = source.readText()
        decode(previous)
        if (!Files.notExists(target.toPath())) {
            // Never overwrite or discard the only copy of an unreadable state.
            val quarantine = File.createTempFile(target.name + "-", ".damaged", target.parentFile)
            target.inputStream().use { input ->
                FileOutputStream(quarantine).use { out ->
                    input.copyTo(out)
                    out.fd.sync()
                }
            }
        }
        if (source == pending) {
            // First installation interrupted after staging. Preserve the only valid bytes.
            publish(pending, target)
        } else {
            replace(target, previous)
        }
    }

    private fun replace(dest: File, content: String) {
        val staged = File(dest.path + ".tmp")
        FileOutputStream(staged).use { stream ->
            stream.write(content.toByteArray(Charsets.UTF_8))
            stream.fd.sync()
        }
        // Unsupported atomic moves and I/O failures propagate to the caller.
        publish(staged, dest)
    }

    private companion object {
        val lock = Any()
    }
}
