#version 460 core
// Copyright (c) 2026 Qyin24 | SPDX-License-Identifier: MIT
// True optical refraction & dispersion shader ported from
// Qyin24/qyin-liquid-glass 3.0.1 (assets/android/core/GlassShader.java).
//
// Samples an offscreen backdrop texture (`uTexture`) directly using exact
// widget-to-backdrop coordinates (`uBgOrigin / uBgSize`), mirroring Qyin's
// `GlassLens.java` — zero Impeller BackdropFilter dirty-rect bugs.

#include <flutter/runtime_effect.glsl>

uniform vec2 uSize;        // slots 0, 1 (logical widget width, height)
uniform vec2 uBgSize;      // slots 2, 3 (logical full backdrop width, height)
uniform vec2 uBgOrigin;    // slots 4, 5 (widget top-left in backdrop logical coords)
uniform float uRadius;     // slot 6 (logical corner radius)
uniform float uKind;       // slot 7 (0=button, 1=dockBase, 2=tabLens, 3=panel)
uniform float uPower;      // slot 8 (press intensity 0..1)
uniform vec2 uLight;       // slots 9, 10 (normalized fingertip -1..1)
uniform float uMaterial;   // slot 11 (0=crystal .. 1=matte)
uniform float uRefraction; // slot 12 (refraction multiplier)
uniform float uShine;      // slot 13 (specular multiplier scaled by reflection style)
uniform float uDarkInk;    // slot 14 (1=light theme / dark ink, 0=dark theme / light ink)

uniform sampler2D uTexture;

out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

float sq(float a) {
  return a * a;
}

float sat(float a) {
  return clamp(a, 0.0, 1.0);
}

float band(float x, float w) {
  return exp(-sq(x / max(w, 0.0001)));
}

vec3 rich(vec3 rgb, float k) {
  float y = dot(rgb, LUMA);
  vec3 v = rgb - y;
  float minV = min(0.0, min(v.r, min(v.g, v.b)));
  float maxV = max(0.0, max(v.r, max(v.g, v.b)));
  float headroom = min(y / (0.0001 - minV), (1.0 - y) / (0.0001 + maxV));
  return y + v * min(k, max(1.0, headroom));
}

// Qyin GlassShader.java soft highlight temper curve
vec3 temper(vec3 body, vec3 gleam, vec3 tint, float daylight, float pressure, float thin, float faint) {
  float energy = max(0.0, dot(gleam, LUMA));
  float peak = mix(0.563, 0.317, faint) + mix(0.24, 0.187, faint) * daylight;
  peak += pressure * mix(0.16, 0.119, faint) * (1.0 - 0.48 * daylight);
  float lobe = mix(mix(0.395, 0.16, faint), 1.0, thin);
  float intensity = (1.0 - exp(-energy * mix(1.41, 1.23, faint))) * peak * lobe;
  vec3 silver = tint + 0.13 * (gleam - vec3(energy));
  return body + max(vec3(0.0), 1.0 - body) * intensity * silver;
}

vec3 sampleScene(vec2 uv) {
  return texture(uTexture, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
}

// 9-tap Gaussian-like soft frost sample around uv
vec3 sampleFrosted(vec2 uv, float spreadDp, vec2 invBgSize) {
  vec2 o = invBgSize * spreadDp;
  vec3 sum = sampleScene(uv) * 0.22;
  sum += sampleScene(uv + vec2(o.x, 0.0)) * 0.12;
  sum += sampleScene(uv - vec2(o.x, 0.0)) * 0.12;
  sum += sampleScene(uv + vec2(0.0, o.y)) * 0.12;
  sum += sampleScene(uv - vec2(0.0, o.y)) * 0.12;
  vec2 d = o * 0.82;
  sum += sampleScene(uv + vec2(d.x, d.y)) * 0.075;
  sum += sampleScene(uv + vec2(-d.x, d.y)) * 0.075;
  sum += sampleScene(uv + vec2(d.x, -d.y)) * 0.075;
  sum += sampleScene(uv + vec2(-d.x, -d.y)) * 0.075;
  return sum;
}

void main() {
  vec2 safeSize = max(uSize, vec2(1.0));
  vec2 safeBg = max(uBgSize, vec2(1.0));
  vec2 invBg = 1.0 / safeBg;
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

  // Exact rounded-rect SDF & outward normal in widget-local logical dp
  vec2 gap = b - abs(local);
  vec2 q = max(abs(local) - (b - vec2(rad)), vec2(0.0));
  float outDist = length(q);
  float inDist = min(max(abs(local.x) - (b.x - rad), abs(local.y) - (b.y - rad)), 0.0);
  float d = -(outDist + inDist - rad); // positive inside glass

  vec2 normal;
  if (outDist > 0.0001) {
    normal = (q / outDist) * sign(local);
  } else {
    normal = (gap.x < gap.y) ? vec2(sign(local.x), 0.0) : vec2(0.0, sign(local.y));
  }

  float aa = 0.65;
  float alpha = smoothstep(-aa, aa, d);

  // Qyin 3.0.1 rolled optical lip geometry (height = lip width, travel = ray bend distance)
  float height = min(0.56 * r, 26.0) * (1.0 + 0.20 * down);
  float travel = min(0.88 * r, 44.0) * (1.0 + 0.14 * down);
  if (isPanel) {
    height = min(0.42 * r, 22.0);
    travel = min(0.68 * r, 34.0);
  } else if (isDockBase) {
    height = min(r * 0.72, 26.0);
    travel = 30.0;
  } else if (isTabLens) {
    height = min(r * 0.80, 22.0 + 6.0 * down);
    travel = min(r * 0.96, 32.0 + 12.0 * down);
  }
  height = max(1.0, min(r, height));

  float t = sat(1.0 - max(0.0, d) / height);
  float arc = t * (1.0 + ((isButton || isTabLens) ? 0.68 : 0.28) * (1.0 - t));
  float roll = 1.0 - sqrt(max(0.0, 1.0 - arc * arc));
  float pathDp = uRefraction * travel * roll;

  // True optical ray bend in FULL backdrop coordinates!
  vec2 bgPos = uBgOrigin + frag;
  vec2 ray = bgPos - normal * pathDp;
  if (isTabLens) {
    // Subtle convex lens magnification inside the gliding tab pill
    vec2 centerBg = uBgOrigin + b;
    ray = centerBg + (ray - centerBg) * (0.90 - 0.06 * down);
  }
  vec2 uv = ray * invBg;

  float frostSpread = mix(1.8, 12.0, sat(uMaterial)) * (isPanel ? 1.15 : (isDockBase ? 1.0 : 0.65));
  vec3 clearSample = sampleScene(uv);
  vec3 softSample = sampleFrosted(uv, frostSpread, invBg);

  // Material blend: 0.0 (水晶 crystal) keeps crisp refracted scenery
  float mixIn = sat(0.04 + 0.96 * uMaterial);
  vec3 c = mix(clearSample, softSample, mixIn);
  if (isTabLens) {
    c = mix(c, clearSample, 0.55 + 0.35 * down);
  } else if (isButton) {
    c = mix(c, clearSample, 0.38 + 0.32 * down);
  }

  // True RGB chromatic dispersion across the curved lip (no fake tint!)
  float dispDp = uRefraction * roll * (isPanel ? 4.2 : (isDockBase ? 4.5 : 6.0));
  vec2 spectral = normal * dispDp * invBg;
  vec3 through = vec3(
    sampleScene(uv + spectral).r,
    clearSample.g,
    sampleScene(uv - spectral).b
  );
  c += (through - clearSample) * (0.55 + 0.85 * t);

  // Rich chroma preservation
  c = rich(c, isPanel ? 1.16 : (isButton ? 1.38 : 1.28));

  float bright = smoothstep(0.28, 0.93, dot(c, LUMA));
  c *= 1.0 - bright * mix(isButton ? 0.14 : 0.10, 0.04, uDarkInk);

  // Directional sun & fingertip interactive light
  vec2 sun = normalize(vec2(-0.68, -0.73) + uLight * 0.52);
  float cosine = dot(normal, sun);
  float alignment = abs(cosine);
  float head = max(cosine, 0.0);
  float tail = max(-cosine, 0.0);
  float sheen = max(0.0, dot(u, sun));

  float rim = band(d - 0.72, 0.75);
  float vSub = band(d - 1.65, 1.9);
  float nd = 1.0 - t;
  float edgeWidth = 0.72 + 0.22 * down;
  float line1 = band(d - 1.35 * edgeWidth, 0.62);
  float line2 = band(d - height * (0.24 + 0.03 * down), 0.75 + 0.035 * height);
  float meniscus = band(d - height * 0.22, height * 0.21);
  float facet = pow(alignment, 3.6);
  float thin = max(band(d - 0.95, 1.25), 0.56 * line2);

  vec2 eyeBg = uBgOrigin + vec2(b.x + 0.94 * local.x, b.y);
  vec3 horizon = sampleFrosted((eyeBg + vec2(0.0, -24.0 + 6.0 * normal.y)) * invBg, 6.0, invBg);
  vec3 lake = sampleFrosted((eyeBg + vec2(0.0, 20.0 - 5.0 * normal.y)) * invBg, 6.0, invBg);
  vec3 wall = mix(lake * 0.76, horizon, smoothstep(-0.35, 0.45, -normal.y));
  vec3 field = 0.36 * softSample + 0.32 * horizon + 0.32 * lake;
  float day = smoothstep(0.05, 0.82, dot(field, LUMA));
  vec3 tint = clamp(vec3(0.944, 0.974, 1.0) + (field - dot(field, LUMA)) * 0.46, 0.78, 1.12);

  vec2 spot = u - uLight;
  float touch = exp(-3.2 * dot(spot, spot)) * down;
  float faint = 0.35; // soft reflection preset feel

  vec3 matColor = c;

  if (isPanel) {
    float veil = 0.04 + 0.16 * uMaterial;
    vec3 tone = mix(vec3(0.04, 0.08, 0.16), vec3(0.974, 0.985, 1.0), uDarkInk);
    c = mix(c, tone, sat(veil));
    c = mix(c, wall, uRefraction * meniscus * 0.26);
    c *= 1.0 - 0.09 * t * t;
    float edge = rim * (0.18 + 0.74 * facet) + line1 * (0.16 + 0.30 * head) + 0.09 * line2;
    vec3 gleam = edge * tint + 0.06 * vSub + 0.16 * meniscus * tail;
    vec3 effect = temper(c, gleam, tint, day, down, thin, faint);
    c = mix(matColor, effect, uShine);
  } else if (isDockBase) {
    vec3 tone = mix(vec3(0.06, 0.08, 0.16), vec3(0.96, 0.98, 1.0), uDarkInk);
    c = mix(c, tone, mix(0.10, 0.24, uMaterial));
    c = mix(c, wall, uRefraction * meniscus * 0.24);
    c *= 1.0 - 0.10 * t;
    vec3 dockBody = c;
    c += line1 * facet * 0.24;
    c += vec3(0.90, 0.94, 1.0) * (rim * (0.10 + 0.64 * alignment * alignment) + vSub * (0.06 + 0.09 * alignment));
    c += vec3(0.60, 0.78, 1.0) * band(nd - 0.16, 0.165) * 0.18 * tail;
    c = temper(dockBody, c - dockBody, tint, day, down, thin, faint);
    c = mix(dockBody, c, uShine);
  } else if (isTabLens) {
    c = mix(c, tint, 0.09 - 0.05 * down);
    c += horizon * (0.08 + 0.10 * down);
    c += vec3(0.84, 0.92, 1.0) * (down * (0.05 + 0.26 * touch));
    vec3 lensBody = c;
    c += line1 * facet * 0.30;
    c += vec3(0.68, 0.88, 1.0) * line2 * (0.10 + 0.28 * tail * down);
    c += vec3(0.92, 0.97, 1.0) * (rim * (0.12 + alignment * alignment * (0.64 + 0.24 * down)) + vSub * (0.07 + 0.11 * head));
    c += vec3(0.66, 0.84, 1.0) * band(d - 3.6, 2.2) * (0.20 + 0.14 * down) * tail;
    c = temper(lensBody, c - lensBody, tint, day, down, thin, faint);
    c = mix(lensBody, c, uShine);
  } else {
    // Crystal button liquid lens
    c = mix(c, tint, 0.06 + 0.05 * sheen * sheen);
    c = mix(c, wall, (0.36 + 0.08 * down) * meniscus * uRefraction);
    c += (0.05 * down + 0.30 * touch) * (1.0 - 0.65 * smoothstep(0.28, 0.93, bright));
    c *= 1.0 - 0.11 * t * t;
    vec3 btnBody = c;
    float entry = pow(head, 4.0);
    float exitLight = pow(tail, 8.0);
    float spark = pow(max(0.0, dot(normal, normalize(vec2(-0.82, -0.49) + 0.38 * uLight))), 18.0);
    c += vec3(0.92, 0.97, 1.0) * (0.05 + 0.28 * head * head + 0.09 * tail) * vSub;
    c += vec3(0.94, 0.98, 1.0) * 0.50 * spark * band(d - height * 0.17, 1.3);
    c += rim * (0.10 + 0.80 * facet);
    c += vec3(1.0, 0.99, 0.96) * line1 * (0.60 * entry + 0.14 * exitLight);
    c += vec3(0.83, 0.91, 1.0) * line2 * (0.48 * exitLight + 0.18 * spark);
    c = temper(btnBody, c - btnBody, tint, day, down, thin, faint);
    c = mix(matColor, c, uShine);
  }

  // Slight edge darkening on light background for crisp liquid thickness
  c *= 1.0 - uDarkInk * day * (0.09 * rim + 0.04 * vSub);

  fragColor = vec4(clamp(c, 0.0, 1.0) * alpha, alpha);
}
