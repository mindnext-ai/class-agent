import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:liquid_glass_ui/liquid_glass_ui.dart';

import '../../features/agent/agent_page.dart';
import '../../features/courses/courses_page.dart';
import '../../features/recording/recording_page.dart';
import '../../features/settings/settings_page.dart';
import '../../features/todos/todos_page.dart';

final appRouterProvider = Provider<GoRouter>((ref) {
  return GoRouter(
    initialLocation: '/recording',
    routes: [
      ShellRoute(
        builder: (context, state, child) => _MainShell(
          location: state.uri.path,
          child: child,
        ),
        routes: [
          GoRoute(path: '/courses', builder: (_, __) => const CoursesPage()),
          GoRoute(path: '/recording', builder: (_, __) => const RecordingPage()),
          GoRoute(path: '/todos', builder: (_, __) => const TodosPage()),
          GoRoute(path: '/agent', builder: (_, __) => const AgentPage()),
          GoRoute(path: '/settings', builder: (_, __) => const SettingsPage()),
        ],
      ),
    ],
  );
});

class _MainShell extends StatelessWidget {
  const _MainShell({required this.location, required this.child});

  final String location;
  final Widget child;

  static const _tabs = [
    (path: '/courses', icon: Icons.menu_book_rounded, label: '课程'),
    (path: '/recording', icon: Icons.mic_rounded, label: '录音'),
    (path: '/todos', icon: Icons.checklist_rounded, label: '待办'),
    (path: '/agent', icon: Icons.auto_awesome_rounded, label: '简报'),
    (path: '/settings', icon: Icons.tune_rounded, label: '设置'),
  ];

  int get _currentIndex {
    final idx = _tabs.indexWhere((t) => location.startsWith(t.path));
    return idx < 0 ? 1 : idx;
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Stack(
      children: [
        // High-contrast vibrant liquid wallpaper so frosted blur, bevels, and
        // prismatic rim highlights pop clearly through every card, button, and dock.
        Positioned.fill(
          child: _AmbientGlassBackdrop(isDark: isDark),
        ),
        Scaffold(
          backgroundColor: Colors.transparent,
          extendBody: true,
          body: child,
          bottomNavigationBar: GlassNavBar(
            currentIndex: _currentIndex,
            items: [
              for (final tab in _tabs) GlassNavItem(icon: tab.icon, label: tab.label),
            ],
            onTap: (index) => context.go(_tabs[index].path),
          ),
        ),
      ],
    );
  }
}

class _AmbientGlassBackdrop extends StatelessWidget {
  const _AmbientGlassBackdrop({required this.isDark});

  final bool isDark;

  @override
  Widget build(BuildContext context) {
    final baseColors = isDark
        ? const [Color(0xFF071127), Color(0xFF102044), Color(0xFF191133)]
        : const [Color(0xFF9AC5FF), Color(0xFFC8E2FF), Color(0xFFDFD5FF)];

    return DecoratedBox(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: baseColors,
        ),
      ),
      child: Stack(
        fit: StackFit.expand,
        children: [
          Positioned(
            top: -70,
            left: -60,
            child: _GlowOrb(
              size: 340,
              color: isDark ? const Color(0xFF2563EB) : const Color(0xFF3B82F6),
              opacity: isDark ? 0.72 : 0.65,
            ),
          ),
          Positioned(
            top: 120,
            right: -70,
            child: _GlowOrb(
              size: 320,
              color: isDark ? const Color(0xFF9333EA) : const Color(0xFF8B5CF6),
              opacity: isDark ? 0.62 : 0.56,
            ),
          ),
          Positioned(
            top: 320,
            left: 20,
            child: _GlowOrb(
              size: 260,
              color: isDark ? const Color(0xFF06B6D4) : const Color(0xFF0EA5E9),
              opacity: isDark ? 0.54 : 0.50,
            ),
          ),
          Positioned(
            bottom: 40,
            left: -40,
            child: _GlowOrb(
              size: 300,
              color: isDark ? const Color(0xFF0284C7) : const Color(0xFF38BDF8),
              opacity: isDark ? 0.62 : 0.56,
            ),
          ),
          Positioned(
            bottom: -50,
            right: -30,
            child: _GlowOrb(
              size: 290,
              color: isDark ? const Color(0xFFEC4899) : const Color(0xFFF43F5E),
              opacity: isDark ? 0.48 : 0.44,
            ),
          ),
          CustomPaint(painter: _RibbonLinesPainter(isDark: isDark)),
        ],
      ),
    );
  }
}

class _GlowOrb extends StatelessWidget {
  const _GlowOrb({
    required this.size,
    required this.color,
    required this.opacity,
  });

  final double size;
  final Color color;
  final double opacity;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        gradient: RadialGradient(
          colors: [
            color.withValues(alpha: opacity),
            color.withValues(alpha: opacity * 0.42),
            color.withValues(alpha: 0.0),
          ],
          stops: const [0.0, 0.55, 1.0],
        ),
      ),
    );
  }
}

class _RibbonLinesPainter extends CustomPainter {
  const _RibbonLinesPainter({required this.isDark});

  final bool isDark;

  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 3.0
      ..color = (isDark ? Colors.white : Colors.white)
          .withValues(alpha: isDark ? 0.16 : 0.34);

    for (var i = -1; i < 6; i++) {
      final startY = i * (size.height / 4.2);
      final path = Path()
        ..moveTo(-40, startY)
        ..cubicTo(
          size.width * 0.30,
          startY + 110,
          size.width * 0.70,
          startY - 85,
          size.width + 40,
          startY + 45,
        );
      canvas.drawPath(path, paint);
    }
  }

  @override
  bool shouldRepaint(covariant _RibbonLinesPainter oldDelegate) => oldDelegate.isDark != isDark;
}
