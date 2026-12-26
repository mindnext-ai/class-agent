#version 460 core
// Copyright (c) 2026 Qyin24 | SPDX-License-Identifier: MIT
// Ported to Flutter Impeller GLSL (local-space CustomPainter overlay) from
// Qyin24/qyin-liquid-glass 3.0.1 (assets/android/core/GlassShader.java).
//
// Paired with Flutter's live BackdropFilter blur layer so nested glass cards,
// buttons, scrolling lists, and animated tab lenses NEVER suffer from dirty-rect
// or saveLayer coordinate drift on Android Impeller.

#include <flutter/runtime_effect.glsl>

uniform vec2 uSize;      // slots 0, 1 (logical widget width, height)
uniform float uRadius;   // slot 2 (logical corner radius)
uniform float uKind;     // slot 3 (0=button, 1=dockBase, 2=tabLens, 3=panel)
uniform float uPower;    // slot 4 (press intensity 0..1)
uniform vec2 uLight;     // slots 5, 6 (normalized fingertip -1..1)
uniform float uMaterial; // slot 7 (0=crystal .. 1=matte)
uniform float uShine;    // slot 8 (specular multiplier 0..2)
uniform float uDarkInk;  // slot 9 (1=light theme / dark ink, 0=dark theme / light ink)

out vec4 fragColor;

float sq(float a) {
  return a * a;
}

float sat(float a) {
  return clamp(a, 0.0, 1.0);
}

float band(float x, float w) {
  return exp(-sq(x / max(w, 0.0001)));
}

void main() {
  vec2 safeSize = max(uSize, vec2(1.0));
  vec2 frag = FlutterFragCoord().xy;
  vec2 b = safeSize * 0.5;
  vec2 local = frag - b;
  vec2 u = local / max(b, vec2(1.0));
  float r = min(b.x, b.y);
  float rad = clamp(uRadius, 0.0, r);

  bool isButton = uKind < 0.5;
  bool isDockBase = uKind >= 0.5 && uKind < 1.5;
  bool isTabLens = uKind >= 1.5 && uKind < 2.5;
  bool isPanel = uKind >= 2.5;

  float down = sat(uPower);

  // Exact rounded-rect SDF & outward normal in widget-local logical coordinates
  vec2 gap = b - abs(local);
  vec2 q = max(abs(local) - (b - vec2(rad)), vec2(0.0));
  float outDist = length(q);
  float inDist = min(max(abs(local.x) - (b.x - rad), abs(local.y) - (b.y - rad)), 0.0);
  float d = -(outDist + inDist - rad); // positive inside shape

  vec2 normal;
  if (outDist > 0.0001) {
    normal = (q / outDist) * sign(local);
  } else {
    normal = (gap.x < gap.y) ? vec2(sign(local.x), 0.0) : vec2(0.0, sign(local.y));
  }

  float shapeMask = smoothstep(-0.6, 0.6, d);

  // Rolled optical lip geometry (Qyin 3.0.1)
  float height = min(0.54 * r, 22.0) * (1.0 + 0.18 * down);
  if (isPanel) {
    height = min(0.40 * r, 18.0);
  } else if (isDockBase) {
    height = min(0.68 * r, 22.0);
  } else if (isTabLens) {
    height = min(0.76 * r, 19.0 + 5.0 * down);
  }
  height = max(1.0, min(r, height));

  float t = sat(1.0 - max(0.0, d) / height);
  float nd = 1.0 - t;

  // Directional sun & fingertip interactive light
  vec2 sun = normalize(vec2(-0.66, -0.75) + uLight * 0.55);
  float cosine = dot(normal, sun);
  float alignment = abs(cosine);
  float head = max(cosine, 0.0);
  float tail = max(-cosine, 0.0);
  float sheen = max(0.0, dot(u, sun));

  // Fine glass optical bands: crisp outer rim, sub-rim refraction, meniscus curve
  float rim = band(d - 0.85, 0.78);
  float innerRim = band(d - 2.4, 1.35);
  float meniscus = band(d - height * 0.28, height * 0.24);
  float facet = pow(alignment, 3.2);
  float entry = pow(head, 3.2);
  float exitLight = pow(tail, 4.5);
  float spark = pow(max(0.0, dot(normal, normalize(vec2(-0.80, -0.52) + 0.40 * uLight))), 14.0);

  // Subtle chromatic dispersion along the curved lip (cool cyan top-left, warm pearl bottom-right)
  vec3 prism = mix(
    vec3(0.62, 0.86, 1.0),
    vec3(1.0, 0.86, 0.96),
    sat(0.5 - 0.5 * dot(normal, vec2(0.75, 0.66)))
  );

  // Fingertip touch glow following press position
  vec2 spot = u - uLight;
  float touch = exp(-3.4 * dot(spot, spot)) * down;

  // Translucent glass body veil (light vs dark theme)
  vec3 bodyColor = mix(vec3(0.09, 0.13, 0.22), vec3(0.98, 0.99, 1.0), uDarkInk);
  float bodyAlpha = 0.0;

  if (isPanel) {
    bodyAlpha = mix(0.24, 0.48, uMaterial);
    if (uDarkInk < 0.5) bodyAlpha *= 0.82;
  } else if (isDockBase) {
    bodyAlpha = mix(0.22, 0.44, uMaterial);
    if (uDarkInk < 0.5) bodyAlpha *= 0.85;
  } else if (isTabLens) {
    bodyAlpha = mix(0.34, 0.54, uMaterial) - 0.10 * down;
  } else {
    // Crystal button body: clearer center so background shines through
    bodyAlpha = mix(0.16, 0.34, uMaterial) + 0.06 * down;
  }

  // Subtle internal vertical depth shading (thick liquid volume)
  float topGlow = sat(1.0 - (frag.y / safeSize.y)) * 0.22;
  float bottomShade = sat(frag.y / safeSize.y) * (uDarkInk > 0.5 ? 0.08 : 0.14);
  vec3 depthTint = mix(bodyColor, vec3(1.0), topGlow * 0.60);
  depthTint *= (1.0 - bottomShade);

  // Chromatic lip tint + bright specular bevels
  vec3 highlightColor = vec3(1.0);
  float rimStrength = rim * (0.30 + 0.70 * facet) + innerRim * (0.16 + 0.40 * entry + 0.26 * exitLight);
  float lensBand = meniscus * (0.14 + 0.30 * tail + 0.20 * entry);
  float caustic = spark * band(d - height * 0.22, 2.0) * 0.58;

  if (isButton) {
    rimStrength *= 1.22;
    lensBand *= 1.30;
  } else if (isTabLens) {
    rimStrength *= 1.38;
    lensBand *= 1.40;
  } else if (isDockBase) {
    rimStrength *= 1.12;
  }

  // Darken outer lip very slightly on light theme to create real 3D glass thickness edge
  float edgeShadow = (uDarkInk > 0.5) ? (band(d - 0.4, 1.0) * 0.14 + sq(t) * 0.07) : 0.0;
  vec3 edgeShadowColor = vec3(0.08, 0.16, 0.30);

  vec3 glassRgb = mix(depthTint, prism, sat(lensBand * 0.65 + innerRim * 0.25));
  glassRgb = mix(glassRgb, edgeShadowColor, edgeShadow);

  // Combine directional specular + sheen + touch glow
  float spec = sat((rimStrength * 0.88 + caustic + sheen * sheen * 0.12 + touch * 0.48) * uShine);
  glassRgb = mix(glassRgb, highlightColor, spec);

  // Also add faint inner refractive band along the rounded lip
  float innerGlow = band(nd - 0.18, 0.16) * (0.12 + 0.16 * tail) * uShine;
  glassRgb = mix(glassRgb, prism, sat(innerGlow));

  // Final alpha: opaque crisp rims, crystal-clear translucent center
  float outAlpha = sat(bodyAlpha + spec * 0.72 + lensBand * 0.30 + edgeShadow * 0.55 + touch * 0.24);
  outAlpha *= shapeMask;

  // Premultiplied alpha output required by Flutter shaders
  fragColor = vec4(clamp(glassRgb, 0.0, 1.0) * outAlpha, outAlpha);
}
