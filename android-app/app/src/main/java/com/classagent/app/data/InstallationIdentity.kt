package com.classagent.app.data

import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

/**
 * One guest per installation and backend. The parent MUST be noBackupFilesDir,
 * so device migration and backup restore never clone a guest credential.
 * Persist before the first request. If the process dies during registration,
 * the same credentials can log in on the next attempt.
 */
internal class InstallationIdentity(private val directory: File) {
    class Credentials(val username: String, val password: String)

    private fun namespace(baseUrl: String): String {
        val normalized = baseUrl.trimEnd('/')
        val uri = URI(normalized)
        require(uri.scheme == "https" && !uri.host.isNullOrBlank())
        require(uri.userInfo == null && uri.query == null && uri.fragment == null)
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    private fun writeAtomically(target: File, text: String) {
        val tmp = File.createTempFile("install-", ".tmp", directory)
        try {
            FileOutputStream(tmp).use {
                it.write(text.toByteArray())
                it.fd.sync()
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            tmp.delete()
        }
    }

    @Synchronized
    fun credentials(baseUrl: String): Credentials {
        val file = File(directory, "guest-${namespace(baseUrl)}")
        if (!file.exists()) {
            val name = "student-${UUID.randomUUID()}"
            val secret = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "")
            writeAtomically(file, "$name\n$secret")
        }
        val parts = file.readLines()
        check(parts.size == 2 && parts[0].matches(Regex("student-[a-f0-9-]{36}")))
        check(parts[1].matches(Regex("[a-f0-9]{64}")))
        return Credentials(parts[0], parts[1])
    }

    @Synchronized
    fun nextRevision(baseUrl: String): Long {
        val file = File(directory, "sync-${namespace(baseUrl)}")
        val next = if (file.exists()) Math.addExact(file.readText().toLong(), 1L) else 1L
        writeAtomically(file, next.toString())
        return next
    }
}
