import 'dart:ui';

import 'package:flutter/material.dart';

import '../painters/glass_border_painter.dart';
import '../theme/glass_theme.dart';

/// Modal bottom sheet container with liquid glass surface and drag handle.
class GlassSheet extends StatelessWidget {
  const GlassSheet({
    super.key,
    required this.child,
    this.padding = const EdgeInsets.fromLTRB(20, 12, 20, 24),
  });

  final Widget child;
  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context) {
    final glass = GlassThemeData.of(context);
    final brightness = Theme.of(context).brightness;
    final sigma = glass.effectiveBlurSigma(isFloatingSurface: true);
    const radius = BorderRadius.vertical(top: Radius.circular(28));

    final body = DecoratedBox(
      decoration: BoxDecoration(
        color: glass.effectiveFillColor(brightness, materialOverride: 0.88),
        borderRadius: radius,
      ),
      child: CustomPaint(
        foregroundPainter: GlassBorderPainter(
          borderRadius: radius,
          brightness: brightness,
          reflection: glass.reflection,
          shine: glass.shine,
        ),
        child: SafeArea(
          top: false,
          child: Padding(
            padding: padding,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Container(
                  width: 40,
                  height: 4,
                  margin: const EdgeInsets.only(bottom: 14),
                  decoration: BoxDecoration(
                    color: (brightness == Brightness.dark ? Colors.white : Colors.black)
                        .withValues(alpha: 0.22),
                    borderRadius: const BorderRadius.all(Radius.circular(2)),
                  ),
                ),
                child,
              ],
            ),
          ),
        ),
      ),
    );

    return RepaintBoundary(
      child: ClipRRect(
        borderRadius: radius,
        child: sigma > 0
            ? BackdropFilter(
                filter: ImageFilter.blur(sigmaX: sigma, sigmaY: sigma),
                child: body,
              )
            : body,
      ),
    );
  }
}
