package com.classagent.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.support.v4.media.session.MediaSessionCompat
import android.util.Log
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps classroom recording alive while the screen is locked and exposes:
 * 1) Persistent notification with quick-mark actions ("没听懂" / "重要").
 * 2) MediaSessionCompat headset button listener (single click = important, double click = confused).
 */
class RecordingForegroundService : Service() {
    companion object {
        const val CHANNEL_ID = "class_agent_recording"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.classagent.app.ACTION_START_RECORDING"
        const val ACTION_STOP = "com.classagent.app.ACTION_STOP_RECORDING"
        const val ACTION_MARK_IMPORTANT = "com.classagent.app.ACTION_MARK_IMPORTANT"
        const val ACTION_MARK_CONFUSED = "com.classagent.app.ACTION_MARK_CONFUSED"
        const val EXTRA_SESSION_ID = "session_id"
        private const val DOUBLE_CLICK_WINDOW_MS = 350L
    }

    private var wakeLock: PowerManager.WakeLock? = null
    private var mediaSession: MediaSessionCompat? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingSingleClick: Runnable? = null
    private var lastClickAtMs = 0L
    private val isCapturingPcm = AtomicBoolean(false)
    private var captureThread: Thread? = null
    private var currentPcmFile: File? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    Log.w("RecordingFGS", "Missing RECORD_AUDIO permission; stopping service safely.")
                    releaseResources()
                    stopSelf()
                    return START_NOT_STICKY
                }
                acquireWakeLock()
                setupMediaSession()
                try {
                    val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    } else {
                        0
                    }
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgsType)
                    startPcmCapture()
                } catch (e: SecurityException) {
                    Log.e("RecordingFGS", "Failed to start microphone foreground service", e)
                    releaseResources()
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            ACTION_MARK_IMPORTANT -> emitMarker("important", "notification", vibrateCount = 1)
            ACTION_MARK_CONFUSED -> emitMarker("confused", "notification", vibrateCount = 2)
            ACTION_STOP -> {
                val saved = stopPcmCapture()
                if (saved != null && saved.exists() && saved.length() >= 3200L) {
                    RecordingMarkerBus.emitAudioFile(RecordingAudioResult(saved, saved.length()))
                }
                releaseResources()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        releaseResources()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ClassAgent::RecordingLock").apply {
            setReferenceCounted(false)
            acquire(3 * 60 * 60 * 1000L)
        }
    }

    private fun setupMediaSession() {
        if (mediaSession != null) return
        mediaSession = MediaSessionCompat(this, "ClassAgentRecording").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onMediaButtonEvent(mediaButtonEvent: Intent?): Boolean {
                    val event = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        mediaButtonEvent?.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        mediaButtonEvent?.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                    } ?: return false

                    if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) {
                        return true
                    }
                    when (event.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_HEADSETHOOK -> {
                            handleHeadsetClick()
                            return true
                        }
                    }
                    return false
                }
            })
            isActive = true
        }
    }

    private fun handleHeadsetClick() {
        val now = System.currentTimeMillis()
        if (now - lastClickAtMs <= DOUBLE_CLICK_WINDOW_MS) {
            pendingSingleClick?.let { mainHandler.removeCallbacks(it) }
            pendingSingleClick = null
            lastClickAtMs = 0L
            emitMarker("confused", "headset", vibrateCount = 2)
        } else {
            lastClickAtMs = now
            val runnable = Runnable {
                pendingSingleClick = null
                emitMarker("important", "headset", vibrateCount = 1)
            }
            pendingSingleClick = runnable
            mainHandler.postDelayed(runnable, DOUBLE_CLICK_WINDOW_MS)
        }
    }

    private fun emitMarker(signalType: String, source: String, vibrateCount: Int) {
        triggerHaptic(vibrateCount)
        RecordingMarkerBus.emit(
            QuickMarkerEvent(
                signalType = signalType,
                source = source,
                timestampMs = System.currentTimeMillis(),
            )
        )
    }

    private fun triggerHaptic(count: Int) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        val timings = if (count >= 2) longArrayOf(0, 60, 80, 60) else longArrayOf(0, 70)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
    }

    private fun startPcmCapture() {
        if (isCapturingPcm.get()) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            Log.w("RecordingFGS", "AudioRecord invalid min buffer size: $minBuf")
            return
        }
        val outFile = File(cacheDir, "last_classroom_recording.pcm")
        currentPcmFile = outFile
        isCapturingPcm.set(true)
        captureThread = Thread({
            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2,
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    Log.w("RecordingFGS", "AudioRecord failed to initialize")
                    return@Thread
                }
                recorder.startRecording()
                val buf = ByteArray(minBuf)
                FileOutputStream(outFile).use { fos ->
                    while (isCapturingPcm.get()) {
                        val read = recorder.read(buf, 0, buf.size)
                        if (read > 0) {
                            fos.write(buf, 0, read)
                        }
                    }
                }
                Log.i("RecordingFGS", "Saved 16kHz PCM: ${outFile.absolutePath} (${outFile.length()} bytes)")
            } catch (e: Exception) {
                Log.w("RecordingFGS", "PCM capture error: ${e.message}")
            } finally {
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
            }
        }, "ClassAgentPcmCapture").also { it.start() }
    }

    private fun stopPcmCapture(): File? {
        isCapturingPcm.set(false)
        runCatching { captureThread?.join(1500L) }
        captureThread = null
        return currentPcmFile
    }

    private fun releaseResources() {
        stopPcmCapture()
        pendingSingleClick?.let { mainHandler.removeCallbacks(it) }
        pendingSingleClick = null
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "课堂录音状态",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "录音期间保持后台运行并提供快捷打点"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, RecordingForegroundService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("课堂记录进行中")
            .setContentText("点击按钮或按耳机键打点（单击=重要，双击=没听懂）")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .addAction(0, "没听懂", actionPendingIntent(ACTION_MARK_CONFUSED, 1))
            .addAction(0, "重要", actionPendingIntent(ACTION_MARK_IMPORTANT, 2))
            .build()
    }
}
