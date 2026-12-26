import 'package:flutter/material.dart';

import 'glass_optical_surface.dart';

/// Liquid glass content card powered by the Qyin24/qyin-liquid-glass optical shader.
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

  /// True for elevated hero cards/overlays that keep blur active in `balanced` fallback mode.
  final bool isFloatingSurface;

  @override
  Widget build(BuildContext context) {
    final surface = GlassOpticalSurface(
      kind: GlassLensKind.panel,
      borderRadius: borderRadius,
      isFloatingSurface: isFloatingSurface,
      material: material,
      shadowBlur: isFloatingSurface ? 26 : 16,
      shadowOffset: const Offset(0, 8),
      child: Padding(padding: padding, child: child),
    );
    return margin != null ? Padding(padding: margin!, child: surface) : surface;
  }
}
