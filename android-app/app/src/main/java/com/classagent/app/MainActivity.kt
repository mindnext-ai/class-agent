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
import androidx.core.content.ContextCompat
import com.classagent.app.ui.ClassAgentComposeApp

class MainActivity : ComponentActivity() {
    private var onPermissionGranted: (() -> Unit)? = null
    private var onPermissionDenied: (() -> Unit)? = null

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
        enableEdgeToEdge()
        setContent {
            ClassAgentComposeApp(
                onRequestStartRecording = { onStarted, onDenied ->
                    requestAndStartRecording(onStarted, onDenied)
                },
                onStopRecording = {
                    val intent = Intent(this, RecordingForegroundService::class.java).apply {
                        action = RecordingForegroundService.ACTION_STOP
                    }
                    startService(intent)
                },
            )
        }
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestAndStartRecording(onStarted: () -> Unit, onDenied: () -> Unit) {
        if (hasRecordAudioPermission()) {
            startRecordingService()
            onStarted()
            return
        }
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        onPermissionGranted = {
            startRecordingService()
            onStarted()
        }
        onPermissionDenied = onDenied
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun startRecordingService() {
        val intent = Intent(this, RecordingForegroundService::class.java).apply {
            action = RecordingForegroundService.ACTION_START
            putExtra(RecordingForegroundService.EXTRA_SESSION_ID, "draft-session")
        }
        ContextCompat.startForegroundService(this, intent)
    }
}
