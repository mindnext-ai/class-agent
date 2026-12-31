package com.classagent.app.agent

import com.classagent.app.agent.runtime.NotificationDispatchPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentNotificationPolicyTest {

    @Test
    fun notificationPolicy_enforcesBudgetQuietWindowPauseAndPermission() {
        // Normal daytime allowed under budget
        assertTrue(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = false, hourOfDay = 15, inClassNow = false, dailySentCount = 0))
        assertTrue(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = false, hourOfDay = 15, inClassNow = false, dailySentCount = 2))

        // Daily cap = 3 blocks the 4th notification
        assertFalse(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = false, hourOfDay = 15, inClassNow = false, dailySentCount = 3))

        // Late-night 23:00-07:00 suppressed
        assertFalse(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = false, hourOfDay = 23, inClassNow = false, dailySentCount = 0))
        assertFalse(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = false, hourOfDay = 6, inClassNow = false, dailySentCount = 0))

        // Class slot suppressed
        assertFalse(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = false, hourOfDay = 10, inClassNow = true, dailySentCount = 0))

        // Paused suppressed
        assertFalse(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = true, hourOfDay = 15, inClassNow = false, dailySentCount = 0))

        // Denied Android 13+ permission degrades silently
        assertFalse(NotificationDispatchPolicy.canNotify(hasPermission = false, paused = false, hourOfDay = 15, inClassNow = false, dailySentCount = 0))
    }
}
