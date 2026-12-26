import 'dart:ui';

import 'package:flutter/material.dart';

import '../painters/glass_border_painter.dart';
import '../theme/glass_theme.dart';

/// Liquid glass content card wrapped in [RepaintBoundary] to prevent full-page repaints.
class GlassCard extends StatelessWidget {
  const GlassCard({
    super.key,
    required this.child,
    this.padding = const EdgeInsets.all(16),
    this.margin,
    this.borderRadius = const BorderRadius.all(Radius.circular(24)),
    this.material,
    this.isFloatingSurface = false,
  });

  final Widget child;
  final EdgeInsetsGeometry padding;
  final EdgeInsetsGeometry? margin;
  final BorderRadius borderRadius;

  /// Optional material override in [0.0 crystal .. 1.0 matte].
  final double? material;

  /// True for floating bars/overlays that keep BackdropFilter enabled in `balanced` mode.
  final bool isFloatingSurface;

  @override
  Widget build(BuildContext context) {
    final glass = GlassThemeData.of(context);
    final brightness = Theme.of(context).brightness;
    final sigma = glass.effectiveBlurSigma(isFloatingSurface: isFloatingSurface);
    final fillColor = glass.effectiveFillColor(brightness, materialOverride: material);

    final surfaceContent = DecoratedBox(
      decoration: BoxDecoration(
        color: fillColor,
        borderRadius: borderRadius,
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: brightness == Brightness.dark ? 0.24 : 0.06),
            blurRadius: isFloatingSurface ? 26 : 16,
            offset: const Offset(0, 8),
          ),
        ],
      ),
      child: CustomPaint(
        foregroundPainter: GlassBorderPainter(
          borderRadius: borderRadius,
          brightness: brightness,
          reflection: glass.reflection,
          shine: glass.shine,
        ),
        child: Padding(padding: padding, child: child),
      ),
    );

    final clipped = ClipRRect(
      borderRadius: borderRadius,
      child: sigma > 0
          ? BackdropFilter(
              filter: ImageFilter.blur(sigmaX: sigma, sigmaY: sigma),
              child: surfaceContent,
            )
          : surfaceContent,
    );

    return RepaintBoundary(
      child: margin != null ? Padding(padding: margin!, child: clipped) : clipped,
    );
  }
}
