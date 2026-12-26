import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/services.dart';

import '../theme/glass_theme.dart';
import 'glass_optical_surface.dart';

class GlassNavItem {
  const GlassNavItem({
    required this.icon,
    required this.label,
  });

  final IconData icon;
  final String label;
}

/// Qyin24/qyin-liquid-glass 3.0.1 continuous sliding navigation dock.
///
/// Features:
/// - Floating refractive lens pill gliding smoothly with damped spring physics.
/// - Press-and-drag continuously across tabs to preview & magnify icons (1.18x)
///   and labels (1.08x), matching `defaults.json -> tabIconScale / tabTextScale`.
class GlassNavBar extends StatefulWidget {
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
  State<GlassNavBar> createState() => _GlassNavBarState();
}

class _GlassNavBarState extends State<GlassNavBar> with SingleTickerProviderStateMixin {
  late final AnimationController _posCtrl;
  bool _dragging = false;
  double _power = 0.0;
  double _lightX = 0.0;

  @override
  void initState() {
    super.initState();
    _posCtrl = AnimationController.unbounded(
      vsync: this,
      value: widget.currentIndex.toDouble(),
    );
  }

  @override
  void didUpdateWidget(covariant GlassNavBar oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!_dragging && oldWidget.currentIndex != widget.currentIndex) {
      _snapTo(widget.currentIndex);
    }
  }

  @override
  void dispose() {
    _posCtrl.dispose();
    super.dispose();
  }

  void _snapTo(int index) {
    final glass = GlassThemeData.of(context);
    final target = index.toDouble().clamp(0.0, (widget.items.length - 1).toDouble());
    if (glass.reduceMotion) {
      _posCtrl.value = target;
      return;
    }
    _posCtrl.animateWith(
      SpringSimulation(GlassMotionTokens.tabsRelease, _posCtrl.value, target, _posCtrl.velocity),
    );
  }

  double _xToIndex(double localX, double barWidth) {
    const inset = 6.0;
    final innerW = math.max(1.0, barWidth - inset * 2);
    final slotW = innerW / widget.items.length;
    final raw = (localX - inset - slotW * 0.5) / slotW;
    return raw.clamp(0.0, (widget.items.length - 1).toDouble());
  }

  void _handleDragStart(DragStartDetails details, double barWidth) {
    setState(() {
      _dragging = true;
      _power = 1.0;
    });
    _posCtrl.stop();
    final target = _xToIndex(details.localPosition.dx, barWidth);
    _lightX = ((details.localPosition.dx / math.max(1.0, barWidth)) * 2 - 1).clamp(-1.0, 1.0);
    _posCtrl.value = target;
    HapticFeedback.selectionClick();
  }

  void _handleDragUpdate(DragUpdateDetails details, double barWidth) {
    final next = _xToIndex(details.localPosition.dx, barWidth);
    _lightX = ((details.localPosition.dx / math.max(1.0, barWidth)) * 2 - 1).clamp(-1.0, 1.0);
    _posCtrl.value = next;
  }

  void _handleDragEnd(DragEndDetails _) {
    final nearest = _posCtrl.value.round().clamp(0, widget.items.length - 1);
    setState(() {
      _dragging = false;
      _power = 0.0;
      _lightX = 0.0;
    });
    _snapTo(nearest);
    if (nearest != widget.currentIndex) {
      widget.onTap(nearest);
    }
  }

  void _handleDragCancel() {
    setState(() {
      _dragging = false;
      _power = 0.0;
      _lightX = 0.0;
    });
    _snapTo(widget.currentIndex);
  }

  @override
  Widget build(BuildContext context) {
    final brightness = Theme.of(context).brightness;
    final primaryColor = Theme.of(context).colorScheme.primary;
    final inactiveColor = brightness == Brightness.dark ? Colors.white70 : Colors.black54;
    const outerRadius = BorderRadius.all(Radius.circular(32));
    const pillRadius = BorderRadius.all(Radius.circular(26));
    const inset = 6.0;

    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
        child: LayoutBuilder(
          builder: (context, constraints) {
            final barWidth = constraints.maxWidth;
            final slotW = (barWidth - inset * 2) / widget.items.length;

            return GestureDetector(
              behavior: HitTestBehavior.opaque,
              onHorizontalDragStart: (d) => _handleDragStart(d, barWidth),
              onHorizontalDragUpdate: (d) => _handleDragUpdate(d, barWidth),
              onHorizontalDragEnd: _handleDragEnd,
              onHorizontalDragCancel: _handleDragCancel,
              child: GlassOpticalSurface(
                kind: GlassLensKind.dockBase,
                borderRadius: outerRadius,
                isFloatingSurface: true,
                shadowBlur: 28,
                shadowOffset: const Offset(0, 12),
                child: SizedBox(
                  height: 66,
                  child: AnimatedBuilder(
                    animation: _posCtrl,
                    builder: (context, _) {
                      final pos = _posCtrl.value.clamp(0.0, (widget.items.length - 1).toDouble());
                      final velStretch = (_posCtrl.velocity.abs() * 0.025).clamp(0.0, 0.14);
                      final pillLeft = inset + pos * slotW;

                      return Stack(
                        alignment: Alignment.centerLeft,
                        children: [
                          // Floating continuous refractive tab lens
                          Positioned(
                            left: pillLeft,
                            top: inset,
                            bottom: inset,
                            width: slotW,
                            child: Transform.scale(
                              scaleX: 1.0 + velStretch + (_dragging ? 0.05 : 0.0),
                              scaleY: 1.0 + (_dragging ? 0.04 : 0.0),
                              child: GlassOpticalSurface(
                                kind: GlassLensKind.tabLens,
                                borderRadius: pillRadius,
                                isFloatingSurface: true,
                                power: _power,
                                lightOffset: Offset(_lightX, 0.0),
                                shadowBlur: _dragging ? 16 : 8,
                                shadowOffset: const Offset(0, 4),
                                child: const SizedBox.expand(),
                              ),
                            ),
                          ),
                          // Tab icons & labels with Qyin smooth proximity magnification
                          Padding(
                            padding: const EdgeInsets.symmetric(horizontal: inset),
                            child: Row(
                              children: [
                                for (var i = 0; i < widget.items.length; i++)
                                  Expanded(
                                    child: Builder(
                                      builder: (_) {
                                        final proximity = (1.0 - (pos - i).abs()).clamp(0.0, 1.0);
                                        final iconScale = 1.0 + 0.18 * proximity;
                                        final textScale = 1.0 + 0.08 * proximity;
                                        final color = Color.lerp(inactiveColor, primaryColor, proximity)!;

                                        return Semantics(
                                          selected: i == widget.currentIndex,
                                          button: true,
                                          label: widget.items[i].label,
                                          child: InkWell(
                                            borderRadius: pillRadius,
                                            splashColor: Colors.transparent,
                                            highlightColor: Colors.transparent,
                                            onTap: () {
                                              HapticFeedback.selectionClick();
                                              _snapTo(i);
                                              widget.onTap(i);
                                            },
                                            child: Column(
                                              mainAxisAlignment: MainAxisAlignment.center,
                                              children: [
                                                Transform.scale(
                                                  scale: iconScale,
                                                  child: Icon(
                                                    widget.items[i].icon,
                                                    size: 21,
                                                    color: color,
                                                  ),
                                                ),
                                                const SizedBox(height: 2),
                                                Transform.scale(
                                                  scale: textScale,
                                                  child: Text(
                                                    widget.items[i].label,
                                                    maxLines: 1,
                                                    overflow: TextOverflow.ellipsis,
                                                    style: TextStyle(
                                                      fontSize: 11,
                                                      fontWeight: proximity > 0.5
                                                          ? FontWeight.w700
                                                          : FontWeight.w500,
                                                      color: color,
                                                    ),
                                                  ),
                                                ),
                                              ],
                                            ),
                                          ),
                                        );
                                      },
                                    ),
                                  ),
                              ],
                            ),
                          ),
                        ],
                      );
                    },
                  ),
                ),
              ),
            );
          },
        ),
      ),
    );
  }
}
