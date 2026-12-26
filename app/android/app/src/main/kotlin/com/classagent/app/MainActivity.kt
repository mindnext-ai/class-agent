package com.classagent.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    companion object {
        private const val METHOD_CHANNEL = "com.classagent.app/recording"
        private const val EVENT_CHANNEL = "com.classagent.app/markers"
        private const val REQ_RECORD_PERMISSIONS = 2001
        var markerEventSink: EventChannel.EventSink? = null
    }

    private var pendingSessionId: String? = null
    private var pendingStartResult: MethodChannel.Result? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENT_CHANNEL)
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                    markerEventSink = events
                }

                override fun onCancel(arguments: Any?) {
                    markerEventSink = null
                }
            })

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, METHOD_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "startService" -> {
                        val sessionId = call.argument<String>("sessionId") ?: "draft-session"
                        handleStartService(sessionId, result)
                    }
                    "stopService" -> {
                        val intent = Intent(this, RecordingForegroundService::class.java).apply {
                            action = RecordingForegroundService.ACTION_STOP
                        }
                        startService(intent)
                        result.success(null)
                    }
                    else -> result.notImplemented()
                }
            }
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun handleStartService(sessionId: String, result: MethodChannel.Result) {
        if (hasRecordAudioPermission()) {
            startRecordingService(sessionId)
            result.success(true)
            return
        }

        if (pendingStartResult != null) {
            result.error("PERMISSION_IN_PROGRESS", "正在请求麦克风权限，请稍候", null)
            return
        }

        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        pendingSessionId = sessionId
        pendingStartResult = result
        ActivityCompat.requestPermissions(this, permissions.toTypedArray(), REQ_RECORD_PERMISSIONS)
    }

    private fun startRecordingService(sessionId: String) {
        val intent = Intent(this, RecordingForegroundService::class.java).apply {
            action = RecordingForegroundService.ACTION_START
            putExtra(RecordingForegroundService.EXTRA_SESSION_ID, sessionId)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_RECORD_PERMISSIONS) return

        val result = pendingStartResult
        val sessionId = pendingSessionId ?: "draft-session"
        pendingStartResult = null
        pendingSessionId = null

        if (hasRecordAudioPermission()) {
            startRecordingService(sessionId)
            result?.success(true)
        } else {
            result?.error("PERMISSION_DENIED", "需要麦克风权限才能开始课堂录音", null)
        }
    }
}
