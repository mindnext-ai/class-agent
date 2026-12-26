import 'dart:ui' as ui;

import 'package:flutter/material.dart';

import '../painters/glass_border_painter.dart';
import '../shader/glass_shader_cache.dart';
import '../theme/glass_theme.dart';

/// Lens kind matching Qyin24/qyin-liquid-glass 3.0.1 optical recipes.
enum GlassLensKind {
  button(0.0),
  dockBase(1.0),
  tabLens(2.0),
  panel(3.0);

  const GlassLensKind(this.uniformValue);
  final double uniformValue;
}

/// Core liquid glass surface combining:
/// 1) Flutter's live [BackdropFilter] Gaussian blur (100% immune to dirty-rect drift & black boxes),
/// 2) Qyin24/qyin-liquid-glass GLSL optical shader drawn in exact local widget coordinates
///    (rolled lip, directional bevel highlights, prism dispersion, meniscus, touch glow).
class GlassOpticalSurface extends StatelessWidget {
  const GlassOpticalSurface({
    super.key,
    required this.child,
    required this.kind,
    required this.borderRadius,
    this.isFloatingSurface = false,
    this.material,
    this.refraction = 1.0,
    this.shine,
    this.power = 0.0,
    this.lightOffset = Offset.zero,
    this.fallbackColor,
    this.shadowColor,
    this.shadowBlur = 18.0,
    this.shadowOffset = const Offset(0, 8),
  });

  final Widget child;
  final GlassLensKind kind;
  final BorderRadius borderRadius;
  final bool isFloatingSurface;
  final double? material;
  final double refraction;
  final double? shine;
  final double power;
  final Offset lightOffset;
  final Color? fallbackColor;
  final Color? shadowColor;
  final double shadowBlur;
  final Offset shadowOffset;

  double _blurSigmaFor(GlassThemeData glass) {
    if (glass.performanceMode == GlassPerformanceMode.eco) return 0.0;
    final m = (material ?? glass.surfaceMaterial).clamp(0.0, 1.0);
    final base = switch (kind) {
      GlassLensKind.panel => 5.5 + 16.5 * m,
      GlassLensKind.dockBase => 7.0 + 16.0 * m,
      GlassLensKind.tabLens => 2.5 + 9.0 * m,
      GlassLensKind.button => 3.0 + 11.0 * m,
    };
    return glass.performanceMode == GlassPerformanceMode.high ? base * 1.15 : base;
  }

  @override
  Widget build(BuildContext context) {
    final glass = GlassThemeData.of(context);
    final brightness = Theme.of(context).brightness;
    final sigma = _blurSigmaFor(glass);
    final useShader = glass.performanceMode != GlassPerformanceMode.eco &&
        GlassShaderCache.program != null;
    final effectiveMaterial = (material ?? glass.surfaceMaterial).clamp(0.0, 1.0);
    final reflectionFactor = 0.42 + 0.58 * glass.reflection.layeredAlpha;
    final effectiveShine = ((shine ?? glass.shine) * reflectionFactor).clamp(0.0, 2.0);
    final fillFallback = fallbackColor ??
        glass.effectiveFillColor(brightness, materialOverride: effectiveMaterial);

    final Widget glassBody = useShader
        ? CustomPaint(
            painter: _QyinGlassOverlayPainter(
              program: GlassShaderCache.program!,
              radius: borderRadius.topLeft.x,
              kind: kind.uniformValue,
              power: power.clamp(0.0, 1.0),
              lightOffset: lightOffset,
              material: effectiveMaterial,
              shine: effectiveShine,
              darkInk: brightness == Brightness.light ? 1.0 : 0.0,
            ),
            child: child,
          )
        : CustomPaint(
            foregroundPainter: GlassBorderPainter(
              borderRadius: borderRadius,
              brightness: brightness,
              reflection: glass.reflection,
              shine: effectiveShine,
              isPressed: power > 0.25,
            ),
            child: ColoredBox(color: fillFallback, child: child),
          );

    return DecoratedBox(
      decoration: BoxDecoration(
        borderRadius: borderRadius,
        boxShadow: [
          BoxShadow(
            color: shadowColor ??
                Colors.black.withValues(alpha: brightness == Brightness.dark ? 0.30 : 0.11),
            blurRadius: shadowBlur,
            offset: shadowOffset,
          ),
        ],
      ),
      child: ClipRRect(
        borderRadius: borderRadius,
        child: sigma > 0
            ? BackdropFilter(
                filter: ui.ImageFilter.blur(sigmaX: sigma, sigmaY: sigma),
                child: glassBody,
              )
            : glassBody,
      ),
    );
  }
}

class _QyinGlassOverlayPainter extends CustomPainter {
  const _QyinGlassOverlayPainter({
    required this.program,
    required this.radius,
    required this.kind,
    required this.power,
    required this.lightOffset,
    required this.material,
    required this.shine,
    required this.darkInk,
  });

  final ui.FragmentProgram program;
  final double radius;
  final double kind;
  final double power;
  final Offset lightOffset;
  final double material;
  final double shine;
  final double darkInk;

  @override
  void paint(Canvas canvas, Size size) {
    if (size.isEmpty) return;
    final shader = program.fragmentShader();
    shader.setFloat(0, size.width);
    shader.setFloat(1, size.height);
    shader.setFloat(2, radius);
    shader.setFloat(3, kind);
    shader.setFloat(4, power);
    shader.setFloat(5, lightOffset.dx.clamp(-1.0, 1.0));
    shader.setFloat(6, lightOffset.dy.clamp(-1.0, 1.0));
    shader.setFloat(7, material);
    shader.setFloat(8, shine);
    shader.setFloat(9, darkInk);

    canvas.drawRect(
      Offset.zero & size,
      Paint()..shader = shader,
    );
  }

  @override
  bool shouldRepaint(covariant _QyinGlassOverlayPainter oldDelegate) {
    return oldDelegate.program != program ||
        oldDelegate.radius != radius ||
        oldDelegate.kind != kind ||
        oldDelegate.power != power ||
        oldDelegate.lightOffset != lightOffset ||
        oldDelegate.material != material ||
        oldDelegate.shine != shine ||
        oldDelegate.darkInk != darkInk;
  }
}
