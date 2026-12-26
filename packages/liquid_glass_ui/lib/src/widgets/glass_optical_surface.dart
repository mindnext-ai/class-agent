import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';

import '../painters/glass_border_painter.dart';
import '../shader/glass_shader_cache.dart';
import '../theme/glass_theme.dart';
import 'glass_backdrop.dart';

/// Lens kind matching Qyin24/qyin-liquid-glass 3.0.1 optical recipes.
enum GlassLensKind {
  button(0.0),
  dockBase(1.0),
  tabLens(2.0),
  panel(3.0);

  const GlassLensKind(this.uniformValue);
  final double uniformValue;
}

/// True optical liquid glass surface mirroring Qyin24/qyin-liquid-glass 3.0.1
/// (`GlassLens.java` + `GlassShader.java`): samples the full offscreen backdrop
/// texture from [GlassBackdropScope] and draws real ray-bent refraction, RGB
/// chromatic dispersion, rolled-lip bevels, and touch highlights directly in
/// widget-local coordinates — zero Impeller BackdropFilter dirty-rect bugs.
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

  @override
  Widget build(BuildContext context) {
    final glass = GlassThemeData.of(context);
    final brightness = Theme.of(context).brightness;
    final backdrop = GlassBackdropScope.of(context);
    final effectiveMaterial = (material ?? glass.surfaceMaterial).clamp(0.0, 1.0);
    final reflectionFactor = 0.48 + 0.52 * glass.reflection.layeredAlpha;
    final effectiveShine = ((shine ?? glass.shine) * reflectionFactor).clamp(0.0, 2.0);
    final program = GlassShaderCache.program;

    final canRefract = glass.performanceMode != GlassPerformanceMode.eco &&
        program != null &&
        backdrop != null &&
        backdrop.image != null &&
        backdrop.renderBox != null &&
        !backdrop.logicalSize.isEmpty;

    final Widget body = canRefract
        ? _QyinRefractionBox(
            program: program,
            backdropImage: backdrop.image!,
            backdropLogicalSize: backdrop.logicalSize,
            backdropBox: backdrop.renderBox!,
            revision: backdrop.revision,
            radius: borderRadius.topLeft.x,
            kind: kind.uniformValue,
            power: power.clamp(0.0, 1.0),
            lightOffset: lightOffset,
            material: effectiveMaterial,
            refraction: refraction,
            shine: effectiveShine,
            darkInk: brightness == Brightness.light ? 1.0 : 0.0,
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
            child: ColoredBox(
              color: fallbackColor ??
                  glass.effectiveFillColor(brightness, materialOverride: effectiveMaterial),
              child: child,
            ),
          );

    return DecoratedBox(
      decoration: BoxDecoration(
        borderRadius: borderRadius,
        boxShadow: [
          BoxShadow(
            color: shadowColor ??
                Colors.black.withValues(alpha: brightness == Brightness.dark ? 0.28 : 0.12),
            blurRadius: shadowBlur,
            offset: shadowOffset,
          ),
        ],
      ),
      child: ClipRRect(
        borderRadius: borderRadius,
        child: body,
      ),
    );
  }
}

class _QyinRefractionBox extends SingleChildRenderObjectWidget {
  const _QyinRefractionBox({
    required this.program,
    required this.backdropImage,
    required this.backdropLogicalSize,
    required this.backdropBox,
    required this.revision,
    required this.radius,
    required this.kind,
    required this.power,
    required this.lightOffset,
    required this.material,
    required this.refraction,
    required this.shine,
    required this.darkInk,
    super.child,
  });

  final ui.FragmentProgram program;
  final ui.Image backdropImage;
  final Size backdropLogicalSize;
  final RenderBox backdropBox;
  final int revision;
  final double radius;
  final double kind;
  final double power;
  final Offset lightOffset;
  final double material;
  final double refraction;
  final double shine;
  final double darkInk;

  @override
  _RenderQyinRefractionBox createRenderObject(BuildContext context) {
    return _RenderQyinRefractionBox(
      program: program,
      backdropImage: backdropImage,
      backdropLogicalSize: backdropLogicalSize,
      backdropBox: backdropBox,
      revision: revision,
      radius: radius,
      kind: kind,
      power: power,
      lightOffset: lightOffset,
      material: material,
      refraction: refraction,
      shine: shine,
      darkInk: darkInk,
    );
  }

  @override
  void updateRenderObject(BuildContext context, _RenderQyinRefractionBox renderObject) {
    renderObject
      ..program = program
      ..backdropImage = backdropImage
      ..backdropLogicalSize = backdropLogicalSize
      ..backdropBox = backdropBox
      ..revision = revision
      ..radius = radius
      ..kind = kind
      ..power = power
      ..lightOffset = lightOffset
      ..material = material
      ..refraction = refraction
      ..shine = shine
      ..darkInk = darkInk;
  }
}

class _RenderQyinRefractionBox extends RenderProxyBox {
  _RenderQyinRefractionBox({
    required ui.FragmentProgram program,
    required ui.Image backdropImage,
    required Size backdropLogicalSize,
    required RenderBox backdropBox,
    required int revision,
    required double radius,
    required double kind,
    required double power,
    required Offset lightOffset,
    required double material,
    required double refraction,
    required double shine,
    required double darkInk,
  })  : _program = program,
        _backdropImage = backdropImage,
        _backdropLogicalSize = backdropLogicalSize,
        _backdropBox = backdropBox,
        _revision = revision,
        _radius = radius,
        _kind = kind,
        _power = power,
        _lightOffset = lightOffset,
        _material = material,
        _refraction = refraction,
        _shine = shine,
        _darkInk = darkInk;

  ui.FragmentProgram _program;
  set program(ui.FragmentProgram v) {
    if (_program == v) return;
    _program = v;
    markNeedsPaint();
  }

  ui.Image _backdropImage;
  set backdropImage(ui.Image v) {
    if (_backdropImage == v) return;
    _backdropImage = v;
    markNeedsPaint();
  }

  Size _backdropLogicalSize;
  set backdropLogicalSize(Size v) {
    if (_backdropLogicalSize == v) return;
    _backdropLogicalSize = v;
    markNeedsPaint();
  }

  RenderBox _backdropBox;
  set backdropBox(RenderBox v) {
    if (_backdropBox == v) return;
    _backdropBox = v;
    markNeedsPaint();
  }

  int _revision;
  set revision(int v) {
    if (_revision == v) return;
    _revision = v;
    markNeedsPaint();
  }

  double _radius;
  set radius(double v) {
    if (_radius == v) return;
    _radius = v;
    markNeedsPaint();
  }

  double _kind;
  set kind(double v) {
    if (_kind == v) return;
    _kind = v;
    markNeedsPaint();
  }

  double _power;
  set power(double v) {
    if (_power == v) return;
    _power = v;
    markNeedsPaint();
  }

  Offset _lightOffset;
  set lightOffset(Offset v) {
    if (_lightOffset == v) return;
    _lightOffset = v;
    markNeedsPaint();
  }

  double _material;
  set material(double v) {
    if (_material == v) return;
    _material = v;
    markNeedsPaint();
  }

  double _refraction;
  set refraction(double v) {
    if (_refraction == v) return;
    _refraction = v;
    markNeedsPaint();
  }

  double _shine;
  set shine(double v) {
    if (_shine == v) return;
    _shine = v;
    markNeedsPaint();
  }

  double _darkInk;
  set darkInk(double v) {
    if (_darkInk == v) return;
    _darkInk = v;
    markNeedsPaint();
  }

  @override
  void paint(PaintingContext context, Offset offset) {
    if (!size.isEmpty && _backdropBox.attached) {
      // Exact widget top-left in the full backdrop's logical coordinate space.
      // Use global subtraction because the backdrop RepaintBoundary is a sibling inside Stack.
      final bgOrigin = localToGlobal(Offset.zero) - _backdropBox.localToGlobal(Offset.zero);
      final shader = _program.fragmentShader();
      shader.setFloat(0, size.width);
      shader.setFloat(1, size.height);
      shader.setFloat(2, _backdropLogicalSize.width);
      shader.setFloat(3, _backdropLogicalSize.height);
      shader.setFloat(4, bgOrigin.dx);
      shader.setFloat(5, bgOrigin.dy);
      shader.setFloat(6, _radius);
      shader.setFloat(7, _kind);
      shader.setFloat(8, _power);
      shader.setFloat(9, _lightOffset.dx.clamp(-1.0, 1.0));
      shader.setFloat(10, _lightOffset.dy.clamp(-1.0, 1.0));
      shader.setFloat(11, _material);
      shader.setFloat(12, _refraction);
      shader.setFloat(13, _shine);
      shader.setFloat(14, _darkInk);
      shader.setImageSampler(0, _backdropImage);

      final canvas = context.canvas;
      canvas.save();
      canvas.translate(offset.dx, offset.dy);
      canvas.drawRect(Offset.zero & size, Paint()..shader = shader);
      canvas.restore();
    }
    super.paint(context, offset);
  }
}
