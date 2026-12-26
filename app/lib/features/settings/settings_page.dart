import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:liquid_glass_ui/liquid_glass_ui.dart';

import '../../app.dart';

class SettingsPage extends ConsumerWidget {
  const SettingsPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final mode = ref.watch(glassPerformanceModeProvider);
    final textTheme = Theme.of(context).textTheme;

    return SafeArea(
      child: ListView(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 108),
        children: [
          Text('设置', style: textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w700)),
          const SizedBox(height: 16),
          GlassCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text('液态玻璃性能模式', style: TextStyle(fontWeight: FontWeight.w600, fontSize: 16)),
                const SizedBox(height: 10),
                SegmentedButton<GlassPerformanceMode>(
                  segments: const [
                    ButtonSegment(value: GlassPerformanceMode.high, label: Text('极致')),
                    ButtonSegment(value: GlassPerformanceMode.balanced, label: Text('均衡')),
                    ButtonSegment(value: GlassPerformanceMode.eco, label: Text('节能')),
                  ],
                  selected: {mode},
                  onSelectionChanged: (selection) {
                    ref.read(glassPerformanceModeProvider.notifier).state = selection.first;
                  },
                ),
              ],
            ),
          ),
          const SizedBox(height: 12),
          const GlassCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('演示模式（1x 音频模拟实时流）', style: TextStyle(fontWeight: FontWeight.w600, fontSize: 16)),
                SizedBox(height: 8),
                Text('Week 3 接入预录 WAV/MP3 分帧推流至 /ws/sessions/{id}/stream，便于可控录屏与答辩。'),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
