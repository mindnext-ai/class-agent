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
    final brightness = Theme.of(context).brightness;
    return DecoratedBox(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: brightness == Brightness.dark
              ? const [Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF0B1120)]
              : const [Color(0xFFE0ECFF), Color(0xFFF3F6FC), Color(0xFFE6EBF8)],
        ),
      ),
      child: Scaffold(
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
    );
  }
}
