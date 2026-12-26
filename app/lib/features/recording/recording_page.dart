import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:liquid_glass_ui/liquid_glass_ui.dart';

import 'recording_native_bridge.dart';

class RecordingPage extends StatefulWidget {
  const RecordingPage({super.key});

  @override
  State<RecordingPage> createState() => _RecordingPageState();
}

class _RecordingPageState extends State<RecordingPage> {
  bool _isRecording = false;
  bool _consentAccepted = false;
  StreamSubscription<Map<String, dynamic>>? _markerSub;
  final List<String> _recentMarkers = [];

  @override
  void initState() {
    super.initState();
    _markerSub = RecordingNativeBridge.markerEvents.listen((event) {
      final type = event['signal_type'] == 'confused' ? '没听懂' : '重要';
      final src = event['source'] == 'headset' ? '耳机' : '通知栏';
      setState(() => _recentMarkers.insert(0, '$type（来自$src）'));
    });
  }

  @override
  void dispose() {
    _markerSub?.cancel();
    super.dispose();
  }

  Future<bool> _ensurePrivacyConsent() async {
    if (_consentAccepted) return true;
    final agreed = await showModalBottomSheet<bool>(
      context: context,
      backgroundColor: Colors.transparent,
      builder: (ctx) => GlassSheet(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('录音与隐私说明', style: Theme.of(ctx).textTheme.titleLarge),
            const SizedBox(height: 10),
            const Text(
              '录音仅用于本节课实时转写、重点标记与复习问答，传输全程加密且默认仅本人可见。'
              '请在开始前确认已征得授课教师同意；可随时一键删除单节课全部数据。',
            ),
            const SizedBox(height: 18),
            Row(
              children: [
                Expanded(
                  child: GlassButton(
                    onPressed: () => Navigator.of(ctx).pop(false),
                    child: const Center(child: Text('取消')),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: GlassButton(
                    color: Theme.of(ctx).colorScheme.primary.withValues(alpha: 0.22),
                    onPressed: () => Navigator.of(ctx).pop(true),
                    child: const Center(child: Text('已知晓并开始')),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
    if (agreed == true) {
      _consentAccepted = true;
      return true;
    }
    return false;
  }

  Future<void> _toggleRecording() async {
    if (!_isRecording) {
      if (!await _ensurePrivacyConsent()) return;
      try {
        await RecordingNativeBridge.startForegroundRecording(sessionId: 'draft-session');
        if (!mounted) return;
        setState(() => _isRecording = true);
      } on MissingPluginException {
        // Non-Android preview hosts do not register the recording MethodChannel.
        if (!mounted) return;
        setState(() => _isRecording = true);
      } on PlatformException catch (e) {
        if (!mounted) return;
        final msg = e.code == 'PERMISSION_DENIED'
            ? '需要麦克风权限才能开始课堂录音'
            : (e.message ?? '启动后台录音服务失败');
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(msg)),
        );
      }
    } else {
      try {
        await RecordingNativeBridge.stopForegroundRecording();
      } on MissingPluginException {
        // Ignore on preview hosts.
      } on PlatformException {
        // Always allow UI to exit recording state.
      }
      if (!mounted) return;
      setState(() => _isRecording = false);
    }
  }

  void _manualMark(String label) {
    setState(() => _recentMarkers.insert(0, '$label（应用内）'));
  }

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return SafeArea(
      child: ListView(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 108),
        children: [
          Row(
            children: [
              Text('课堂记录', style: textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w700)),
              const Spacer(),
              GlassPill(
                label: _isRecording ? '录音中' : '就绪',
                color: _isRecording ? const Color(0xFFDC2626) : const Color(0xFF2563EB),
                icon: _isRecording ? Icons.fiber_manual_record : Icons.mic_none_rounded,
              ),
            ],
          ),
          const SizedBox(height: 16),
          GlassCard(
            isFloatingSurface: true,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('实时字幕', style: textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w600)),
                const SizedBox(height: 10),
                Text(
                  _isRecording
                      ? '正在监听课堂语音……（Week 1 接入 DashScope 流式字幕后实时滚动）'
                      : '点击下方按钮开始记录，支持锁屏通知栏与耳机按键快捷打点（单击=重要，双击=没听懂）。',
                  style: textTheme.bodyMedium?.copyWith(height: 1.5),
                ),
                const SizedBox(height: 18),
                Center(
                  child: GlassButton(
                    color: (_isRecording ? const Color(0xFFDC2626) : const Color(0xFF2563EB))
                        .withValues(alpha: 0.22),
                    onPressed: _toggleRecording,
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(_isRecording ? Icons.stop_rounded : Icons.mic_rounded),
                        const SizedBox(width: 8),
                        Text(_isRecording ? '结束记录' : '一键开始记录'),
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 16),
                Row(
                  children: [
                    Expanded(
                      child: GlassButton(
                        onPressed: () => _manualMark('没听懂'),
                        child: const Center(child: Text('没听懂')),
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: GlassButton(
                        onPressed: () => _manualMark('重要'),
                        child: const Center(child: Text('重要')),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
          const SizedBox(height: 16),
          GlassCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('时间轴标记', style: textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w600)),
                const SizedBox(height: 8),
                if (_recentMarkers.isEmpty)
                  const Text('暂无标记。课中 AI 信号与手动打点将按音频毫秒时间戳对齐。')
                else
                  Wrap(
                    spacing: 8,
                    runSpacing: 8,
                    children: [
                      for (final item in _recentMarkers.take(10))
                        GlassPill(
                          label: item,
                          color: item.startsWith('没听懂')
                              ? const Color(0xFFD97706)
                              : const Color(0xFF2563EB),
                        ),
                    ],
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
