package com.classagent.app.ui

import com.classagent.app.domain.model.AudioTranscriptSegment
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.LearningLoopEngine
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.components.PrismalGlassButton
import com.styropyr0.prismal.components.PrismalGlassSlider
import com.styropyr0.prismal.components.PrismalSegmentedControl
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

/**
 * In-app Audio Evidence Player Sheet ("原文溯源 · 跳听录音时间点").
 * Uses MediaPlayer when a real local audio file exists on disk, or Chinese TTS
 * synchronized with verbatim timestamped classroom transcript segments for demo archives.
 */
@Composable
fun AudioEvidencePlayerSheet(
    archive: ClassArchiveItem,
    initialTimestampSec: Int,
    highlightExcerpt: String? = null,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    backdrop: PrismalBackdrop,
    chromatic: Float,
    onAskFollowUp: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val totalSec = archive.durationSeconds.coerceAtLeast(60)
    var currentSec by remember(archive.id, initialTimestampSec) {
        mutableIntStateOf(initialTimestampSec.coerceIn(0, totalSec))
    }
    var isPlaying by remember(archive.id, initialTimestampSec) { mutableStateOf(true) }
    var lastSpokenSegSec by remember(archive.id) { mutableIntStateOf(-1) }

    val realAudioFile = remember(archive.audioFilePath) {
        val path = archive.audioFilePath
        if (path.isNullOrBlank()) null else File(path).takeIf { it.exists() && it.length() > 1024L && !path.endsWith(".pcm") }
    }

    val mediaPlayer = remember(realAudioFile?.absolutePath) {
        if (realAudioFile == null) null
        else runCatching {
            MediaPlayer().apply {
                setDataSource(realAudioFile.absolutePath)
                prepare()
            }
        }.getOrNull()
    }

    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val langRes = instance?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                ttsReady = langRes != TextToSpeech.LANG_MISSING_DATA && langRes != TextToSpeech.LANG_NOT_SUPPORTED
                instance?.setSpeechRate(1.05f)
            }
        }
        instance
    }

    val segments = remember(archive.transcriptSegments, archive.topic) {
        if (archive.transcriptSegments.isNotEmpty()) archive.transcriptSegments
        else listOf(
            AudioTranscriptSegment(
                timestampSec = initialTimestampSec.coerceIn(0, totalSec),
                label = "录音片段",
                text = highlightExcerpt?.ifBlank { archive.topic } ?: archive.topic,
            ),
        )
    }

    val activeSegment = remember(currentSec, segments) {
        segments.lastOrNull { it.timestampSec <= currentSec } ?: segments.first()
    }

    fun seekTo(sec: Int) {
        val clamped = sec.coerceIn(0, totalSec)
        currentSec = clamped
        lastSpokenSegSec = -1
        mediaPlayer?.let { mp ->
            runCatching { mp.seekTo(clamped * 1000) }
        }
    }

    // Cleanup native playback resources on dismiss
    DisposableEffect(mediaPlayer, tts) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    // Sync real MediaPlayer play/pause & initial seek
    LaunchedEffect(mediaPlayer, initialTimestampSec) {
        mediaPlayer?.let { mp ->
            runCatching { mp.seekTo(initialTimestampSec.coerceIn(0, totalSec) * 1000) }
        }
    }

    LaunchedEffect(isPlaying, mediaPlayer) {
        if (mediaPlayer != null) {
            runCatching {
                if (isPlaying && !mediaPlayer.isPlaying) mediaPlayer.start()
                else if (!isPlaying && mediaPlayer.isPlaying) mediaPlayer.pause()
            }
        } else if (!isPlaying) {
            runCatching { tts.stop() }
        }
    }

    // Speak active segment when playing via TTS fallback
    LaunchedEffect(isPlaying, activeSegment.timestampSec, ttsReady, mediaPlayer) {
        if (mediaPlayer == null && isPlaying && ttsReady && lastSpokenSegSec != activeSegment.timestampSec) {
            lastSpokenSegSec = activeSegment.timestampSec
            runCatching {
                tts.stop()
                tts.speak(activeSegment.text, TextToSpeech.QUEUE_FLUSH, null, "seg-${activeSegment.timestampSec}")
            }
        }
    }

    // Advance playhead every second while playing
    LaunchedEffect(isPlaying, mediaPlayer, totalSec) {
        while (isPlaying) {
            delay(1000L)
            if (mediaPlayer != null) {
                val sec = runCatching { mediaPlayer.currentPosition / 1000 }.getOrDefault(currentSec + 1)
                currentSec = sec.coerceIn(0, totalSec)
                if (runCatching { !mediaPlayer.isPlaying }.getOrDefault(false)) {
                    isPlaying = false
                }
            } else {
                if (currentSec < totalSec) currentSec += 1 else isPlaying = false
            }
        }
    }

    val sheetBg = if (darkTheme) Color(0xFF181818) else Color(0xFFF7F7F9)
    val cardBg = if (darkTheme) Color(0xFF242424) else Color.White
    val activeSegBg = tokens.accent.copy(alpha = if (darkTheme) 0.18f else 0.10f)
    val glassTint = if (darkTheme) Color(0xFF363739) else Color.White

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (darkTheme) 0.62f else 0.36f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(sheetBg)
                .border(0.6.dp, tokens.border, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                )
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Grab handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(tokens.textTertiary.copy(alpha = 0.45f)),
            )

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(TablerIcons.WaveSine, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            archive.courseName,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(DesignRadii.tag))
                                .background(tokens.accent.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                "原文溯源",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accent,
                            )
                        }
                    }
                    Text(
                        "${archive.topic} · ${archive.dateLabel}",
                        fontSize = 12.sp,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                PrismalGlassButton(
                    onClick = onDismiss,
                    backdrop = backdrop,
                    modifier = Modifier.size(38.dp),
                    height = 38.dp,
                    tint = glassTint,
                    tintAlpha = if (darkTheme) 0.72f else 0.78f,
                    shape = { CircleShape },
                    contentPadding = PaddingValues(0.dp),
                    chromaticAberration = chromatic * 0.25f,
                ) {
                    Icon(TablerIcons.X, contentDescription = "关闭", tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                }
            }

            // Player Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg)
                    .border(0.6.dp, tokens.border, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        LearningLoopEngine.formatTimestampSec(currentSec),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.accent,
                    )
                    Text(
                        if (realAudioFile != null) "原始课堂音频回放" else "原声模拟回放 · 同步字幕高亮",
                        fontSize = 11.sp,
                        color = tokens.textTertiary,
                    )
                    Text(
                        LearningLoopEngine.formatTimestampSec(totalSec),
                        fontSize = 12.sp,
                        color = tokens.textSecondary,
                    )
                }

                val activeSegIdx = remember(activeSegment.timestampSec, segments) {
                    segments.indexOfFirst { it.timestampSec == activeSegment.timestampSec }.coerceAtLeast(0)
                }

                // Native PrismalAGSL Liquid Glass Slider with refraction droplet thumb & haptics
                PrismalGlassSlider(
                    value = { currentSec.toFloat() },
                    onValueChange = { seekTo(it.toInt()) },
                    valueRange = 0f..totalSec.toFloat(),
                    visibilityThreshold = 1f,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    hapticFeedback = true,
                    accentColor = tokens.accent,
                )

                // Native PrismalAGSL Liquid Glass Segmented Control for timestamp markers
                if (segments.size >= 2) {
                    PrismalSegmentedControl(
                        labels = segments.map { LearningLoopEngine.formatTimestampSec(it.timestampSec) },
                        selectedIndex = activeSegIdx,
                        onSelected = { idx ->
                            segments.getOrNull(idx)?.let { seg ->
                                seekTo(seg.timestampSec)
                                isPlaying = true
                            }
                        },
                        backdrop = backdrop,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        textColor = tokens.textPrimary,
                        trackColor = if (darkTheme) Color(0xFF1A1A1C) else Color(0xFFEBEBF0),
                        thumbColor = if (darkTheme) Color(0xFF363739) else Color.White,
                        height = 36.dp,
                        chromaticAberration = chromatic * 0.2f,
                    )
                } else {
                    val onlySeg = segments.first()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(tokens.accent)
                            .clickable {
                                seekTo(onlySeg.timestampSec)
                                isPlaying = true
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            LearningLoopEngine.formatTimestampSec(onlySeg.timestampSec),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.onAccent,
                        )
                    }
                }

                // Native PrismalAGSL Liquid Glass Controls: -10s / Play-Pause / +10s
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    PrismalGlassButton(
                        onClick = { seekTo(currentSec - 10) },
                        backdrop = backdrop,
                        height = 40.dp,
                        tint = glassTint,
                        tintAlpha = if (darkTheme) 0.68f else 0.78f,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        chromaticAberration = chromatic * 0.2f,
                    ) {
                        Text("-10s", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                    }
                    Spacer(Modifier.width(18.dp))
                    PrismalGlassButton(
                        onClick = {
                            if (!isPlaying && currentSec >= totalSec) seekTo(0)
                            isPlaying = !isPlaying
                        },
                        backdrop = backdrop,
                        modifier = Modifier.size(54.dp),
                        height = 54.dp,
                        tint = tokens.accent,
                        tintAlpha = 0.88f,
                        shape = { CircleShape },
                        contentPadding = PaddingValues(0.dp),
                        chromaticAberration = 0f,
                    ) {
                        Icon(
                            if (isPlaying) TablerIcons.PlayerPause else TablerIcons.PlayerPlay,
                            contentDescription = if (isPlaying) "暂停" else "播放",
                            tint = tokens.onAccent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(18.dp))
                    PrismalGlassButton(
                        onClick = { seekTo(currentSec + 10) },
                        backdrop = backdrop,
                        height = 40.dp,
                        tint = glassTint,
                        tintAlpha = if (darkTheme) 0.68f else 0.78f,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        chromaticAberration = chromatic * 0.2f,
                    ) {
                        Text("+10s", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                    }
                }
            }

            // Synchronized transcript list
            Text(
                "课堂原文逐字稿（点击任意片段跳转）",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textSecondary,
            )

            val transcriptListState = rememberLazyListState()
            val activeSegIndex = remember(activeSegment.timestampSec, segments) {
                segments.indexOfFirst { it.timestampSec == activeSegment.timestampSec }.coerceAtLeast(0)
            }
            LaunchedEffect(activeSegIndex) {
                transcriptListState.animateScrollToItem(activeSegIndex)
            }

            LazyColumn(
                state = transcriptListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(segments, key = { idx, seg -> "${seg.timestampSec}-$idx" }) { _, seg ->
                    val isActive = seg.timestampSec == activeSegment.timestampSec
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isActive) activeSegBg else cardBg)
                            .border(
                                if (isActive) 1.dp else 0.6.dp,
                                if (isActive) tokens.accent else tokens.border,
                                RoundedCornerShape(16.dp),
                            )
                            .clickable {
                                seekTo(seg.timestampSec)
                                isPlaying = true
                            }
                            .padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                LearningLoopEngine.formatTimestampSec(seg.timestampSec),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isActive) tokens.accent else tokens.textSecondary,
                            )
                            Text(
                                seg.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isActive) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(DesignRadii.tag))
                                        .background(tokens.accent)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        if (isPlaying) "播放中" else "已定位",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.onAccent,
                                    )
                                }
                            }
                        }
                        Text(
                            seg.text,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = if (isActive) tokens.textPrimary else tokens.textSecondary,
                        )
                    }
                }
            }

            // Bottom action pill: ask follow-up about the active timestamp
            PrismalGlassButton(
                onClick = {
                    val ts = LearningLoopEngine.formatTimestampSec(activeSegment.timestampSec)
                    onDismiss()
                    onAskFollowUp("结合《${archive.courseName}》录音 [$ts] 这段原文，给我举一个更直观的例子并出 1 道自测题：${activeSegment.text.take(60)}")
                },
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
                height = 46.dp,
                tint = tokens.accent,
                tintAlpha = 0.90f,
                chromaticAberration = 0f,
            ) {
                Icon(TablerIcons.Sparkles, contentDescription = null, tint = tokens.onAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "围绕 [${LearningLoopEngine.formatTimestampSec(activeSegment.timestampSec)}] 追问小研",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.onAccent,
                )
            }
        }
    }
}
