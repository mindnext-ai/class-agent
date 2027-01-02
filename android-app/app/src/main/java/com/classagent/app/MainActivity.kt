package com.classagent.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.ContextCompat
import com.classagent.app.agent.runtime.AgentNotificationDispatcher
import com.classagent.app.ui.ClassAgentComposeApp

class MainActivity : ComponentActivity() {
    private var onPermissionGranted: (() -> Unit)? = null
    private var onPermissionDenied: (() -> Unit)? = null
    private var openTabRequest = mutableIntStateOf(-1)
    private var openTabSeq = mutableIntStateOf(0)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Single-shot: never re-prompt automatically if user denies.
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (hasRecordAudioPermission()) {
                onPermissionGranted?.invoke()
            } else {
                onPermissionDenied?.invoke()
            }
            onPermissionGranted = null
            onPermissionDenied = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AgentNotificationDispatcher.registerClockBridge()
        handleDeepLinkIntent(intent)
        enableEdgeToEdge()
        setContent {
            ClassAgentComposeApp(
                onRequestStartRecording = { id, name, backend, onDenied ->
                    requestAndStartRecording(id, name, backend, onDenied)
                },
                onStopRecording = {
                    val intent = Intent(this, RecordingForegroundService::class.java).apply {
                        action = RecordingForegroundService.ACTION_STOP
                    }
                    startService(intent)
                },
                openTabRequest = openTabRequest.intValue,
                openTabSignal = openTabSeq.intValue,
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !AgentNotificationDispatcher.hasNotificationPermission(this)
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val target = intent?.getIntExtra(AgentNotificationDispatcher.EXTRA_OPEN_TAB, -1) ?: -1
        if (target >= 0) {
            openTabRequest.intValue = target
            openTabSeq.intValue += 1
        }
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestAndStartRecording(
        id: String,
        name: String,
        backend: String,
        onDenied: () -> Unit,
    ) {
        val start: () -> Unit = {
            val intent = Intent(this, RecordingForegroundService::class.java).apply {
                action = RecordingForegroundService.ACTION_START
                putExtra(RecordingForegroundService.EXTRA_COURSE_ID, id)
                putExtra(RecordingForegroundService.EXTRA_COURSE_NAME, name)
                putExtra(RecordingForegroundService.EXTRA_BACKEND, backend)
            }
            try {
                ContextCompat.startForegroundService(this, intent)
            } catch (_: Exception) {
                onDenied()
            }
        }
        if (hasRecordAudioPermission()) {
            start()
            return
        }
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        onPermissionGranted = start
        onPermissionDenied = onDenied
        permissionLauncher.launch(perms.toTypedArray())
    }
}
