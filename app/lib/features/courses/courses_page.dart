import 'package:flutter/material.dart';
import 'package:liquid_glass_ui/liquid_glass_ui.dart';

class CoursesPage extends StatelessWidget {
  const CoursesPage({super.key});

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return SafeArea(
      child: ListView(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 108),
        children: [
          Text('课程与热词', style: textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w700)),
          const SizedBox(height: 16),
          const GlassCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('课程列表（脚手架）', style: TextStyle(fontWeight: FontWeight.w600, fontSize: 16)),
                SizedBox(height: 8),
                Text('支持手动录入课程、.ics 课表导入、上传大纲/课件自动抽取 DashScope 热词表。'),
              ],
            ),
          ),
          const SizedBox(height: 12),
          const GlassCard(
            child: Row(
              children: [
                Expanded(child: Text('课程知识图谱 / 互动测验')),
                GlassPill(label: '复赛预留', color: Color(0xFF64748B)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
