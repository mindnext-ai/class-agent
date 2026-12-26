import 'dart:ui';

import 'package:flutter/material.dart';

import '../painters/glass_border_painter.dart';
import '../theme/glass_theme.dart';

class GlassNavItem {
  const GlassNavItem({
    required this.icon,
    required this.label,
  });

  final IconData icon;
  final String label;
}

/// Floating capsule bottom navigation bar with damped pill transition.
class GlassNavBar extends StatelessWidget {
  const GlassNavBar({
    super.key,
    required this.items,
    required this.currentIndex,
    required this.onTap,
  });

  final List<GlassNavItem> items;
  final int currentIndex;
  final ValueChanged<int> onTap;

  @override
  Widget build(BuildContext context) {
    final glass = GlassThemeData.of(context);
    final brightness = Theme.of(context).brightness;
    final sigma = glass.effectiveBlurSigma(isFloatingSurface: true);
    const radius = BorderRadius.all(Radius.circular(32));
    final fillColor = glass.effectiveFillColor(brightness, materialOverride: 0.76);
    final activePillColor = brightness == Brightness.dark
        ? Colors.white.withValues(alpha: 0.16)
        : Colors.white.withValues(alpha: 0.72);
    final primaryColor = Theme.of(context).colorScheme.primary;
    final inactiveColor = brightness == Brightness.dark ? Colors.white70 : Colors.black54;

    final body = DecoratedBox(
      decoration: BoxDecoration(
        color: fillColor,
        borderRadius: radius,
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: brightness == Brightness.dark ? 0.30 : 0.10),
            blurRadius: 28,
            offset: const Offset(0, 12),
          ),
        ],
      ),
      child: CustomPaint(
        foregroundPainter: GlassBorderPainter(
          borderRadius: radius,
          brightness: brightness,
          reflection: glass.reflection,
          shine: glass.shine,
        ),
        child: Padding(
          padding: const EdgeInsets.all(6),
          child: SizedBox(
            height: 54,
            child: Row(
              children: [
                for (var i = 0; i < items.length; i++)
                  Expanded(
                    child: Semantics(
                      selected: i == currentIndex,
                      button: true,
                      label: items[i].label,
                      child: InkWell(
                        borderRadius: const BorderRadius.all(Radius.circular(26)),
                        onTap: () => onTap(i),
                        child: AnimatedContainer(
                          duration: glass.reduceMotion
                              ? Duration.zero
                              : const Duration(milliseconds: 220),
                          curve: Curves.easeOutCubic,
                          decoration: BoxDecoration(
                            color: i == currentIndex ? activePillColor : Colors.transparent,
                            borderRadius: const BorderRadius.all(Radius.circular(26)),
                          ),
                          child: Column(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              Icon(
                                items[i].icon,
                                size: 21,
                                color: i == currentIndex ? primaryColor : inactiveColor,
                              ),
                              const SizedBox(height: 2),
                              Text(
                                items[i].label,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(
                                  fontSize: 11,
                                  fontWeight: i == currentIndex ? FontWeight.w600 : FontWeight.w500,
                                  color: i == currentIndex ? primaryColor : inactiveColor,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ),
      ),
    );

    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
        child: RepaintBoundary(
          child: ClipRRect(
            borderRadius: radius,
            child: sigma > 0
                ? BackdropFilter(
                    filter: ImageFilter.blur(sigmaX: sigma, sigmaY: sigma),
                    child: body,
                  )
                : body,
          ),
        ),
      ),
    );
  }
}
