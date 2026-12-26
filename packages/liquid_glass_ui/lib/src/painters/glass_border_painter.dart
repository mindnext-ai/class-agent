import 'package:flutter/material.dart';

import '../theme/glass_theme.dart';

/// Paints a directional specular rim mimicking curved liquid glass thickness.
class GlassBorderPainter extends CustomPainter {
  const GlassBorderPainter({
    required this.borderRadius,
    required this.brightness,
    required this.reflection,
    this.shine = 1.0,
    this.strokeWidth = 1.15,
    this.isPressed = false,
  });

  final BorderRadius borderRadius;
  final Brightness brightness;
  final GlassReflectionStyle reflection;
  final double shine;
  final double strokeWidth;
  final bool isPressed;

  @override
  void paint(Canvas canvas, Size size) {
    final rect = Offset.zero & size;
    final rrect = borderRadius.toRRect(rect).deflate(strokeWidth * 0.5);
    final intensity = (reflection.layeredAlpha * shine * (isPressed ? 1.25 : 1.0)).clamp(0.15, 1.0);
    final baseHighlight = brightness == Brightness.dark ? Colors.white : Colors.white;

    final rimShader = LinearGradient(
      begin: Alignment.topLeft,
      end: Alignment.bottomRight,
      colors: [
        baseHighlight.withValues(alpha: (0.72 * intensity).clamp(0.0, 0.92)),
        baseHighlight.withValues(alpha: (0.14 * intensity).clamp(0.0, 0.35)),
        baseHighlight.withValues(alpha: (0.06 * intensity).clamp(0.0, 0.22)),
        baseHighlight.withValues(alpha: (0.42 * intensity).clamp(0.0, 0.65)),
      ],
      stops: const [0.0, 0.34, 0.68, 1.0],
    ).createShader(rect);

    final paint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = strokeWidth
      ..shader = rimShader;

    canvas.drawRRect(rrect, paint);
  }

  @override
  bool shouldRepaint(covariant GlassBorderPainter oldDelegate) {
    return oldDelegate.borderRadius != borderRadius ||
        oldDelegate.brightness != brightness ||
        oldDelegate.reflection != reflection ||
        oldDelegate.shine != shine ||
        oldDelegate.strokeWidth != strokeWidth ||
        oldDelegate.isPressed != isPressed;
  }
}
