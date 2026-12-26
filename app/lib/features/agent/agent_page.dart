import 'package:flutter/material.dart';
import 'package:liquid_glass_ui/liquid_glass_ui.dart';

class AgentPage extends StatelessWidget {
  const AgentPage({super.key});

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return SafeArea(
      child: ListView(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 108),
        children: [
          Text('每日简报与日志', style: textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w700)),
          const SizedBox(height: 16),
          const GlassCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('今日学习简报', style: TextStyle(fontWeight: FontWeight.w600, fontSize: 16)),
                SizedBox(height: 8),
                Text('汇总当日课程、待办截止与复习提示；所有主动动作写入 AgentActionLog 并支持撤销与关闭。'),
              ],
            ),
          ),
          const SizedBox(height: 12),
          const GlassCard(
            child: Row(
              children: [
                Expanded(child: Text('遗忘曲线排期 / 苏格拉底辅导')),
                GlassPill(label: '复赛预留', color: Color(0xFF64748B)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
