import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/services.dart';

import '../theme/glass_theme.dart';
import 'glass_optical_surface.dart';

/// Interactive liquid glass button with Qyin optical refraction, nonlinear damped
/// drag displacement, anisotropic stretch, fingertip glow tracking, and spring rebound.
class GlassButton extends StatefulWidget {
  const GlassButton({
    super.key,
    required this.onPressed,
    required this.child,
    this.color,
    this.padding = const EdgeInsets.symmetric(horizontal: 20, vertical: 13),
    this.borderRadius = const BorderRadius.all(Radius.circular(999)),
    this.enableHaptics = true,
    this.material,
  });

  final VoidCallback? onPressed;
  final Widget child;
  final Color? color;
  final EdgeInsetsGeometry padding;
  final BorderRadius borderRadius;
  final bool enableHaptics;

  /// Optional material override in [0.0 crystal .. 1.0 matte]; inherits theme by default.
  final double? material;

  @override
  State<GlassButton> createState() => _GlassButtonState();
}

class _GlassButtonState extends State<GlassButton> with TickerProviderStateMixin {
  late final AnimationController _scaleCtrl;
  late final AnimationController _dragXCtrl;
  late final AnimationController _dragYCtrl;
  double _power = 0.0;
  Offset _lightOffset = Offset.zero;
  Offset? _downPos;
  bool _moved = false;

  @override
  void initState() {
    super.initState();
    _scaleCtrl = AnimationController.unbounded(vsync: this, value: 1.0);
    _dragXCtrl = AnimationController.unbounded(vsync: this, value: 0.0);
    _dragYCtrl = AnimationController.unbounded(vsync: this, value: 0.0);
  }

  @override
  void dispose() {
    _scaleCtrl.dispose();
    _dragXCtrl.dispose();
    _dragYCtrl.dispose();
    super.dispose();
  }

  void _springTo(AnimationController ctrl, double target, SpringDescription spring) {
    final glass = GlassThemeData.of(context);
    if (glass.reduceMotion) {
      ctrl.value = target;
      return;
    }
    ctrl.animateWith(SpringSimulation(spring, ctrl.value, target, ctrl.velocity));
  }

  void _updateLight(Offset localPos, Size size) {
    if (size.width <= 0 || size.height <= 0) return;
    final nx = (localPos.dx / size.width * 2 - 1).clamp(-1.0, 1.0);
    final ny = (localPos.dy / size.height * 2 - 1).clamp(-1.0, 1.0);
    _lightOffset = Offset(nx, ny);
  }

  void _onPanDown(DragDownDetails details) {
    if (widget.onPressed == null) return;
    final box = context.findRenderObject() as RenderBox?;
    _downPos = details.localPosition;
    _moved = false;
    if (box != null) _updateLight(details.localPosition, box.size);
    if (widget.enableHaptics) HapticFeedback.lightImpact();
    setState(() => _power = 1.0);
    _springTo(_scaleCtrl, 0.96, GlassMotionTokens.press);
  }

  void _onPanUpdate(DragUpdateDetails details) {
    if (widget.onPressed == null || _downPos == null) return;
    final box = context.findRenderObject() as RenderBox?;
    if (box == null) return;
    final delta = details.localPosition - _downPos!;
    if (delta.distance > 12) _moved = true;
    final dx = GlassMotionTokens.dampedDragOffset(delta.dx, box.size.width);
    final dy = GlassMotionTokens.dampedDragOffset(delta.dy, box.size.height);
    _dragXCtrl.value = dx;
    _dragYCtrl.value = dy;
    _updateLight(details.localPosition, box.size);
    setState(() {});
  }

  void _onPanEnd(DragEndDetails _) {
    final shouldTap = widget.onPressed != null && !_moved;
    _release();
    if (shouldTap) widget.onPressed?.call();
  }

  void _onPanCancel() => _release();

  void _onTapUp(TapUpDetails _) {
    final shouldTap = widget.onPressed != null;
    _release();
    if (shouldTap) widget.onPressed?.call();
  }

  void _release() {
    _downPos = null;
    setState(() {
      _power = 0.0;
      _lightOffset = Offset.zero;
    });
    _springTo(_scaleCtrl, 1.0, GlassMotionTokens.tapRelease);
    _springTo(_dragXCtrl, 0.0, GlassMotionTokens.tapRelease);
    _springTo(_dragYCtrl, 0.0, GlassMotionTokens.tapRelease);
  }

  @override
  Widget build(BuildContext context) {
    final anim = Listenable.merge([_scaleCtrl, _dragXCtrl, _dragYCtrl]);
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onPanDown: _onPanDown,
      onPanUpdate: _onPanUpdate,
      onPanEnd: _onPanEnd,
      onPanCancel: _onPanCancel,
      onTapUp: _onTapUp,
      child: AnimatedBuilder(
        animation: anim,
        builder: (context, _) {
          final dx = _dragXCtrl.value;
          final dy = _dragYCtrl.value;
          final stretchX = _scaleCtrl.value + (dx.abs() * 0.0025).clamp(0.0, 0.08);
          final stretchY = _scaleCtrl.value + (dy.abs() * 0.0025).clamp(0.0, 0.06);
          return Transform.translate(
            offset: Offset(dx, dy),
            child: Transform.scale(
              scaleX: stretchX,
              scaleY: stretchY,
              child: GlassOpticalSurface(
                kind: GlassLensKind.button,
                borderRadius: widget.borderRadius,
                material: widget.material,
                power: _power,
                lightOffset: _lightOffset,
                isFloatingSurface: true,
                shadowBlur: _power > 0.2 ? 12 : 18,
                shadowOffset: Offset(0, _power > 0.2 ? 4 : 8),
                child: ColoredBox(
                  color: widget.color ?? Colors.transparent,
                  child: Opacity(
                    opacity: widget.onPressed == null ? 0.5 : 1.0,
                    child: Padding(padding: widget.padding, child: widget.child),
                  ),
                ),
              ),
            ),
          );
        },
      ),
    );
  }
}
