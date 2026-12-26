import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/services.dart';

import '../painters/glass_border_painter.dart';
import '../theme/glass_theme.dart';

/// Interactive liquid glass button using interruptible spring physics
/// ported from Qyin24/qyin-liquid-glass 3.0.1.
class GlassButton extends StatefulWidget {
  const GlassButton({
    super.key,
    required this.onPressed,
    required this.child,
    this.color,
    this.padding = const EdgeInsets.symmetric(horizontal: 20, vertical: 13),
    this.borderRadius = const BorderRadius.all(Radius.circular(999)),
    this.enableHaptics = true,
  });

  final VoidCallback? onPressed;
  final Widget child;
  final Color? color;
  final EdgeInsetsGeometry padding;
  final BorderRadius borderRadius;
  final bool enableHaptics;

  @override
  State<GlassButton> createState() => _GlassButtonState();
}

class _GlassButtonState extends State<GlassButton> with SingleTickerProviderStateMixin {
  late final AnimationController _controller;
  bool _pressed = false;

  @override
  void initState() {
    super.initState();
    _controller = AnimationController.unbounded(vsync: this, value: 1.0);
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _animateTo(double target, SpringDescription spring) {
    final glass = GlassThemeData.of(context);
    if (glass.reduceMotion) {
      _controller.value = target;
      return;
    }
    final simulation = SpringSimulation(spring, _controller.value, target, _controller.velocity);
    _controller.animateWith(simulation);
  }

  void _handleTapDown(TapDownDetails _) {
    if (widget.onPressed == null) return;
    setState(() => _pressed = true);
    if (widget.enableHaptics) {
      HapticFeedback.lightImpact();
    }
    _animateTo(0.95, GlassMotionTokens.press);
  }

  void _handleTapUp(TapUpDetails _) {
    if (widget.onPressed == null) return;
    setState(() => _pressed = false);
    _animateTo(1.0, GlassMotionTokens.tapRelease);
    widget.onPressed?.call();
  }

  void _handleTapCancel() {
    setState(() => _pressed = false);
    _animateTo(1.0, GlassMotionTokens.tapRelease);
  }

  @override
  Widget build(BuildContext context) {
    final glass = GlassThemeData.of(context);
    final brightness = Theme.of(context).brightness;
    final tint = widget.color ?? glass.effectiveFillColor(brightness, materialOverride: 0.65);

    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTapDown: _handleTapDown,
      onTapUp: _handleTapUp,
      onTapCancel: _handleTapCancel,
      child: AnimatedBuilder(
        animation: _controller,
        builder: (context, child) {
          return Transform.scale(scale: _controller.value, child: child);
        },
        child: DecoratedBox(
          decoration: BoxDecoration(
            color: widget.onPressed == null ? tint.withValues(alpha: 0.4) : tint,
            borderRadius: widget.borderRadius,
          ),
          child: CustomPaint(
            foregroundPainter: GlassBorderPainter(
              borderRadius: widget.borderRadius,
              brightness: brightness,
              reflection: glass.reflection,
              shine: glass.shine,
              isPressed: _pressed,
            ),
            child: Padding(padding: widget.padding, child: widget.child),
          ),
        ),
      ),
    );
  }
}
