import 'package:flutter/material.dart';

import 'glass_optical_surface.dart';

/// Modal bottom sheet container with Qyin liquid glass optical surface and drag handle.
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
    final brightness = Theme.of(context).brightness;
    const radius = BorderRadius.vertical(top: Radius.circular(28));

    return GlassOpticalSurface(
      kind: GlassLensKind.panel,
      borderRadius: radius,
      isFloatingSurface: true,
      shadowBlur: 32,
      shadowOffset: const Offset(0, -6),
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
                      .withValues(alpha: 0.24),
                  borderRadius: const BorderRadius.all(Radius.circular(2)),
                ),
              ),
              child,
            ],
          ),
        ),
      ),
    );
  }
}
