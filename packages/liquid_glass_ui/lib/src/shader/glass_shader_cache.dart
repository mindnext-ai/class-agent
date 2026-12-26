import 'dart:ui' as ui;

import 'package:flutter/foundation.dart';

/// Loads and caches the Qyin24/qyin-liquid-glass GLSL fragment program for Impeller.
class GlassShaderCache {
  GlassShaderCache._();

  static const String _assetPath = 'packages/liquid_glass_ui/shaders/qyin_liquid_glass.frag';

  static ui.FragmentProgram? _program;
  static bool _attempted = false;

  /// Preloads the shader program before first frame so glass surfaces refract immediately.
  static Future<void> warmup() async {
    if (_attempted) return;
    _attempted = true;
    try {
      _program = await ui.FragmentProgram.fromAsset(_assetPath);
    } catch (e) {
      if (kDebugMode) {
        debugPrint('[liquid_glass_ui] Shader load failed, falling back to layered blur: $e');
      }
      _program = null;
    }
  }

  static ui.FragmentProgram? get program => _program;

  static bool get isSupported => ui.ImageFilter.isShaderFilterSupported && _program != null;
}
