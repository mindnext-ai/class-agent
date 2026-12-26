import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';

/// Holds a live offscreen texture snapshot ([ui.Image]) of the background layer behind
/// glass widgets, mirroring `GlassLens.Backdrop` in Qyin24/qyin-liquid-glass 3.0.1.
class GlassBackdropData {
  const GlassBackdropData({
    required this.image,
    required this.logicalSize,
    required this.pixelRatio,
    required this.renderBox,
    required this.revision,
  });

  final ui.Image? image;
  final Size logicalSize;
  final double pixelRatio;
  final RenderBox? renderBox;
  final int revision;
}

class _GlassBackdropInherited extends InheritedWidget {
  const _GlassBackdropInherited({
    required this.data,
    required super.child,
  });

  final GlassBackdropData data;

  @override
  bool updateShouldNotify(covariant _GlassBackdropInherited oldWidget) {
    return oldWidget.data.image != data.image ||
        oldWidget.data.logicalSize != data.logicalSize ||
        oldWidget.data.revision != data.revision;
  }
}

/// Captures [background] into an offscreen [ui.Image] texture so descendant glass
/// surfaces can perform true pixel-level optical refraction and RGB chromatic dispersion
/// without relying on Impeller's cropped `ImageFilter.shader` backdrop.
class GlassBackdropScope extends StatefulWidget {
  const GlassBackdropScope({
    super.key,
    required this.background,
    required this.child,
    this.captureKey,
  });

  final Widget background;
  final Widget child;

  /// Optional key that triggers a recapture when changed (e.g. brightness or wallpaper change).
  final Object? captureKey;

  static GlassBackdropData? of(BuildContext context) {
    return context.dependOnInheritedWidgetOfExactType<_GlassBackdropInherited>()?.data;
  }

  /// Request an immediate backdrop recapture (e.g. after dynamic background change).
  static void requestRecapture(BuildContext context) {
    context.findAncestorStateOfType<_GlassBackdropScopeState>()?._scheduleCapture();
  }

  @override
  State<GlassBackdropScope> createState() => _GlassBackdropScopeState();
}

class _GlassBackdropScopeState extends State<GlassBackdropScope> {
  final GlobalKey _boundaryKey = GlobalKey();
  ui.Image? _snapshot;
  Size _logicalSize = Size.zero;
  double _pixelRatio = 1.0;
  int _revision = 0;
  bool _capturing = false;

  @override
  void initState() {
    super.initState();
    _scheduleCapture();
  }

  @override
  void didUpdateWidget(covariant GlassBackdropScope oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.captureKey != widget.captureKey) {
      _scheduleCapture();
    }
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _scheduleCapture();
  }

  @override
  void dispose() {
    _snapshot?.dispose();
    _snapshot = null;
    super.dispose();
  }

  void _scheduleCapture() {
    WidgetsBinding.instance.addPostFrameCallback((_) => _capture());
  }

  Future<void> _capture() async {
    if (!mounted || _capturing) return;
    final boundary = _boundaryKey.currentContext?.findRenderObject() as RenderRepaintBoundary?;
    if (boundary == null || !boundary.hasSize || boundary.size.isEmpty) return;

    final dpr = MediaQuery.devicePixelRatioOf(context).clamp(1.0, 2.0);
    _capturing = true;
    try {
      final image = await boundary.toImage(pixelRatio: dpr);
      if (!mounted) {
        image.dispose();
        return;
      }
      final prev = _snapshot;
      setState(() {
        _snapshot = image;
        _logicalSize = boundary.size;
        _pixelRatio = dpr;
        _revision += 1;
      });
      prev?.dispose();
    } catch (_) {
      // Retry on next frame if layer wasn't painted yet.
    } finally {
      _capturing = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    final box = _boundaryKey.currentContext?.findRenderObject() as RenderBox?;
    return Stack(
      fit: StackFit.expand,
      children: [
        RepaintBoundary(
          key: _boundaryKey,
          child: widget.background,
        ),
        _GlassBackdropInherited(
          data: GlassBackdropData(
            image: _snapshot,
            logicalSize: _logicalSize,
            pixelRatio: _pixelRatio,
            renderBox: box,
            revision: _revision,
          ),
          child: widget.child,
        ),
      ],
    );
  }
}
