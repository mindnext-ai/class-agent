import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';

/// Quality / degradation modes aligned with Qyin24/qyin-liquid-glass 3.0.1.
enum GlassPerformanceMode {
  /// Full BackdropFilter blur + multi-layer specular rim + full spring motion.
  high,

  /// Balanced default: moderate blur for key floating surfaces, lightweight cards.
  balanced,

  /// Eco fallback: disables BackdropFilter, keeps translucent fill + rim + tap feedback.
  eco,
}

/// Reflection intensity styles from qyin-liquid-glass (`soft` / `subtle` / `crystal`).
enum GlassReflectionStyle {
  soft(layeredAlpha: 0.56),
  subtle(layeredAlpha: 0.29),
  crystal(layeredAlpha: 1.00);

  const GlassReflectionStyle({required this.layeredAlpha});

  /// Layered highlight opacity factor from `defaults.json -> reflection.*.layered`.
  final double layeredAlpha;
}

/// Spring motion constants ported directly from Qyin24/qyin-liquid-glass 3.0.1
/// (`assets/presets/defaults.json -> motion`), converted to Flutter SpringDescription
/// where stiffness = omega^2 and damping = 2 * zeta * omega (unit mass = 1.0).
class GlassMotionTokens {
  const GlassMotionTokens._();

  static SpringDescription springFromOmegaZeta(double omega, double zeta) {
    return SpringDescription(
      mass: 1.0,
      stiffness: omega * omega,
      damping: 2.0 * zeta * omega,
    );
  }

  /// Button press: omega=28, zeta=0.78
  static final SpringDescription press = springFromOmegaZeta(28.0, 0.78);

  /// Button drag follow: omega=37, zeta=0.78
  static final SpringDescription drag = springFromOmegaZeta(37.0, 0.78);

  /// Tap release settle: omega=20, zeta=0.59
  static final SpringDescription tapRelease = springFromOmegaZeta(20.0, 0.59);

  /// Tabs active pill drag: omega=39, zeta=0.86
  static final SpringDescription tabsDrag = springFromOmegaZeta(39.0, 0.86);

  /// Tabs release snap: omega=17.8, zeta=0.85
  static final SpringDescription tabsRelease = springFromOmegaZeta(17.8, 0.85);

  /// Tabs settle after close approach: omega=18.5, zeta=0.72
  static final SpringDescription settle = springFromOmegaZeta(18.5, 0.72);

  /// Nonlinear drag displacement: 0.19 * tanh(2.4 * offset / width)
  static const double maxDisplacementRatio = 0.19;
  static const double nonlinearGain = 2.4;

  static double dampedDragOffset(double deltaPx, double widthPx) {
    if (widthPx <= 0) return 0;
    final normalized = (nonlinearGain * deltaPx) / widthPx;
    final ePos = math.exp(normalized.clamp(-10.0, 10.0));
    final eNeg = math.exp((-normalized).clamp(-10.0, 10.0));
    final tanhValue = (ePos - eNeg) / (ePos + eNeg);
    return widthPx * maxDisplacementRatio * tanhValue;
  }
}

/// Theme extension providing shared Liquid Glass tokens across the app.
@immutable
class GlassThemeData extends ThemeExtension<GlassThemeData> {
  const GlassThemeData({
    this.performanceMode = GlassPerformanceMode.balanced,
    this.reflection = GlassReflectionStyle.soft,
    this.surfaceMaterial = 0.82,
    this.baseTint = const Color(0xFFFFFFFF),
    this.darkTint = const Color(0xFF101828),
    this.shine = 1.0,
    this.blurSigma = 18.0,
    this.reduceMotion = false,
  });

  final GlassPerformanceMode performanceMode;
  final GlassReflectionStyle reflection;

  /// Continuous material blend between crystal (0.0) and matte frost (1.0).
  /// Default 0.82 matches `components.surface.material` in qyin-liquid-glass 3.0.1.
  final double surfaceMaterial;

  final Color baseTint;
  final Color darkTint;
  final double shine;
  final double blurSigma;
  final bool reduceMotion;

  static GlassThemeData of(BuildContext context) {
    return Theme.of(context).extension<GlassThemeData>() ?? const GlassThemeData();
  }

  /// Effective blur sigma respecting the active performance mode.
  double effectiveBlurSigma({required bool isFloatingSurface}) {
    switch (performanceMode) {
      case GlassPerformanceMode.high:
        return blurSigma * (0.65 + 0.35 * surfaceMaterial);
      case GlassPerformanceMode.balanced:
        return isFloatingSurface ? blurSigma * 0.72 : 0.0;
      case GlassPerformanceMode.eco:
        return 0.0;
    }
  }

  /// Effective fill color keeping text contrast clear across light & dark themes.
  Color effectiveFillColor(Brightness brightness, {double? materialOverride}) {
    final m = (materialOverride ?? surfaceMaterial).clamp(0.0, 1.0);
    final alpha = 0.14 + 0.56 * m;
    if (brightness == Brightness.dark) {
      return darkTint.withValues(alpha: (alpha * 0.82).clamp(0.20, 0.72));
    }
    return baseTint.withValues(alpha: alpha.clamp(0.18, 0.76));
  }

  @override
  GlassThemeData copyWith({
    GlassPerformanceMode? performanceMode,
    GlassReflectionStyle? reflection,
    double? surfaceMaterial,
    Color? baseTint,
    Color? darkTint,
    double? shine,
    double? blurSigma,
    bool? reduceMotion,
  }) {
    return GlassThemeData(
      performanceMode: performanceMode ?? this.performanceMode,
      reflection: reflection ?? this.reflection,
      surfaceMaterial: surfaceMaterial ?? this.surfaceMaterial,
      baseTint: baseTint ?? this.baseTint,
      darkTint: darkTint ?? this.darkTint,
      shine: shine ?? this.shine,
      blurSigma: blurSigma ?? this.blurSigma,
      reduceMotion: reduceMotion ?? this.reduceMotion,
    );
  }

  @override
  GlassThemeData lerp(ThemeExtension<GlassThemeData>? other, double t) {
    if (other is! GlassThemeData) return this;
    return GlassThemeData(
      performanceMode: t < 0.5 ? performanceMode : other.performanceMode,
      reflection: t < 0.5 ? reflection : other.reflection,
      surfaceMaterial: lerpDouble(surfaceMaterial, other.surfaceMaterial, t),
      baseTint: Color.lerp(baseTint, other.baseTint, t) ?? baseTint,
      darkTint: Color.lerp(darkTint, other.darkTint, t) ?? darkTint,
      shine: lerpDouble(shine, other.shine, t),
      blurSigma: lerpDouble(blurSigma, other.blurSigma, t),
      reduceMotion: t < 0.5 ? reduceMotion : other.reduceMotion,
    );
  }

  static double lerpDouble(double a, double b, double t) => a + (b - a) * t;
}
