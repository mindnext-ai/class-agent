package com.classagent.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InstallationIdentityTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val backend = "https://example.test/api/v1"

    @Test
    fun p001_credentialsAreStablePerInstallationAndBackendOnly() {
        val first = temporary.newFolder()
        val one = InstallationIdentity(first)
        val id = one.credentials(backend)
        val reload = InstallationIdentity(first).credentials("$backend/")
        assertEquals(id.username, reload.username)
        assertEquals(id.password, reload.password)
        assertNotEquals(id.username, InstallationIdentity(temporary.newFolder()).credentials(backend).username)
        assertNotEquals(id.password, one.credentials("https://another.test/api/v1").password)
        assertNotEquals("demo_student", id.username)
    }

    @Test
    fun p001_corruptIdentityOrCleartextFailsClosed() {
        val root = temporary.newFolder()
        val one = InstallationIdentity(root)
        one.credentials(backend)
        val credential = root.listFiles().orEmpty().single()
        credential.writeText("damaged")
        assertTrue(runCatching { InstallationIdentity(root).credentials(backend) }.isFailure)
        assertEquals("damaged", credential.readText())
        assertTrue(runCatching { one.credentials("http://example.test") }.isFailure)
    }

    @Test
    fun p009_snapshotOrderSurvivesProcessRestart() {
        val root = temporary.newFolder()
        assertEquals(1L, InstallationIdentity(root).nextRevision(backend))
        assertEquals(2L, InstallationIdentity(root).nextRevision(backend))
    }

    @Test
    fun p133_invalidAnswerCannotDefaultToTheFirstOption() {
        val keys = listOf("A", "B")
        assertFalse(isGradable(keys, "Z"))
        assertFalse(isGradable(keys, ""))
        assertFalse(isGradable(listOf("A", "A"), "A"))
        assertTrue(isGradable(keys, "B"))
    }
}
