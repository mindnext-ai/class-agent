import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:liquid_glass_ui/liquid_glass_ui.dart';

import 'core/router/app_router.dart';

/// App-wide liquid glass performance mode toggle (high / balanced / eco).
final glassPerformanceModeProvider = StateProvider<GlassPerformanceMode>(
  (ref) => GlassPerformanceMode.balanced,
);

class ClassAgentApp extends ConsumerWidget {
  const ClassAgentApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final glassMode = ref.watch(glassPerformanceModeProvider);
    final router = ref.watch(appRouterProvider);

    final lightTheme = ThemeData(
      useMaterial3: true,
      brightness: Brightness.light,
      colorSchemeSeed: const Color(0xFF2563EB),
      extensions: [
        GlassThemeData(
          performanceMode: glassMode,
          reflection: GlassReflectionStyle.soft,
          surfaceMaterial: 0.0, // 水晶 (crystal)
          shine: 1.0,
        ),
      ],
    );

    final darkTheme = ThemeData(
      useMaterial3: true,
      brightness: Brightness.dark,
      colorSchemeSeed: const Color(0xFF60A5FA),
      extensions: [
        GlassThemeData(
          performanceMode: glassMode,
          reflection: GlassReflectionStyle.soft,
          surfaceMaterial: 0.0, // 水晶 (crystal)
          shine: 1.0,
        ),
      ],
    );

    return MaterialApp.router(
      title: 'Class Agent',
      debugShowCheckedModeBanner: false,
      theme: lightTheme,
      darkTheme: darkTheme,
      routerConfig: router,
    );
  }
}
