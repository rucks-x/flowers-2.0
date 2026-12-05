package com.rucksgames.flowers.effects

/** Shader único (GLSL ES 1.0) com todos os ajustes de imagem do Flowers. */
internal object LookShader {
    const val VERTEX = """
attribute vec4 aFramePosition;
varying vec2 vUv;
void main() {
  gl_Position = aFramePosition;
  vUv = aFramePosition.xy * 0.5 + 0.5;
}
"""

    const val FRAGMENT = """
precision highp float;
uniform sampler2D uTexSampler;
varying vec2 vUv;
uniform vec2 uTexel;
uniform float uTime;
uniform float uAspect;
uniform vec4 uA;   // temperatura, matiz, realces, sombras
uniform vec4 uB;   // brancos, pretos, fade, vinheta
uniform vec4 uC;   // granulado, nitidez, desfoque, redução de ruído
uniform vec3 uH0; uniform vec3 uH1; uniform vec3 uH2; uniform vec3 uH3;
uniform vec3 uH4; uniform vec3 uH5; uniform vec3 uH6; uniform vec3 uH7;
uniform vec3 uH8; uniform vec3 uH9; uniform vec3 uH10;
uniform vec4 uKey;   // rgb, ligado
uniform vec4 uKeyP;  // força, suavidade, derramamento
uniform vec4 uMask;  // tipo, inverter, borda, rotação(rad)
uniform vec4 uMaskG; // cx, cy, w, h
uniform vec4 uFx1;   // escurecer, clarear, rgb split, linhas
uniform vec4 uFx2;   // ruído, glitch, posterizar, inverter
uniform vec4 uFx3;   // mono, espelho, onda, tom vermelho
uniform vec4 uFx4;   // cortina
uniform vec3 uBg;

float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

vec3 rgb2hsv(vec3 c) {
  vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
  vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
  vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
  float d = q.x - min(q.w, q.y);
  float e = 1.0e-10;
  return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}
vec3 hsv2rgb(vec3 c) {
  vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
  vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
  return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
}

float hueW(float h, float center, float width) {
  float d = abs(h - center);
  d = min(d, 1.0 - d);
  return clamp(1.0 - d / width, 0.0, 1.0);
}

void band(float h, float s, float center, vec3 adj, inout vec3 acc) {
  float w = hueW(h, center, 0.09) * smoothstep(0.05, 0.25, s);
  acc += adj * w;
}

vec3 blurAt(vec2 uv, float r) {
  vec3 s = vec3(0.0);
  for (int x = -2; x <= 2; x++) {
    for (int y = -2; y <= 2; y++) {
      s += texture2D(uTexSampler, uv + vec2(float(x), float(y)) * uTexel * r).rgb;
    }
  }
  return s / 25.0;
}

vec2 rot(vec2 p, float a) { float c = cos(a); float s = sin(a); return vec2(c * p.x - s * p.y, s * p.x + c * p.y); }

float maskValue() {
  float t = uMask.x;
  if (t < 0.5) return 1.0;
  vec2 p = vUv - vec2(uMaskG.x, 1.0 - uMaskG.y);
  p.x *= uAspect;
  p = rot(p, uMask.w);
  float f = max(uMask.z, 0.001);
  float hw = max(uMaskG.z * 0.5 * uAspect, 0.001);
  float hh = max(uMaskG.w * 0.5, 0.001);
  float m = 1.0;
  if (t < 1.5) {            // linear
    m = smoothstep(-f, f, p.y);
  } else if (t < 2.5) {     // espelho
    m = 1.0 - smoothstep(hh - f, hh + f, abs(p.y));
  } else if (t < 3.5) {     // círculo
    float d = length(vec2(p.x / hw, p.y / hh));
    m = 1.0 - smoothstep(1.0 - f * 4.0, 1.0 + f * 4.0, d);
  } else if (t < 4.5) {     // retângulo
    float d = max(abs(p.x) / hw, abs(p.y) / hh);
    m = 1.0 - smoothstep(1.0 - f * 4.0, 1.0 + f * 4.0, d);
  } else if (t < 5.5) {     // coração
    vec2 q = vec2(p.x / hw, p.y / hh) * 1.2;
    q.y += 0.25;
    float a = q.x * q.x + q.y * q.y - 1.0;
    float d = a * a * a - q.x * q.x * q.y * q.y * q.y;
    m = 1.0 - smoothstep(-f * 4.0, f * 4.0, d);
  } else {                  // estrela
    vec2 q = vec2(p.x / hw, p.y / hh);
    float ang = atan(q.y, q.x);
    float r = 0.55 + 0.45 * cos(5.0 * ang) * 0.6;
    m = 1.0 - smoothstep(r - f * 4.0, r + f * 4.0, length(q));
  }
  if (uMask.y > 0.5) m = 1.0 - m;
  return m;
}

void main() {
  vec2 uv = vUv;
  if (uFx3.y > 0.5) uv.x = uv.x < 0.5 ? uv.x : 1.0 - uv.x;
  if (uFx3.y > 1.5) uv.y = uv.y < 0.5 ? uv.y : 1.0 - uv.y;
  if (uFx3.z > 0.0) uv.x += sin(uv.y * 22.0 + uTime * 4.0) * 0.012 * uFx3.z;
  if (uFx2.y > 0.0) {
    float bandY = floor(uv.y * 24.0);
    float r = hash(vec2(bandY, floor(uTime * 12.0)));
    if (r < uFx2.y * 0.35) uv.x += (hash(vec2(bandY, floor(uTime * 30.0))) - 0.5) * 0.15 * uFx2.y;
  }

  vec3 c = texture2D(uTexSampler, uv).rgb;
  if (uFx1.z > 0.0) {
    float o = uFx1.z * 0.01;
    c.r = texture2D(uTexSampler, uv + vec2(o, 0.0)).r;
    c.b = texture2D(uTexSampler, uv - vec2(o, 0.0)).b;
  }
  if (uC.z > 0.0) c = mix(c, blurAt(uv, 1.0 + uC.z * 6.0), min(1.0, uC.z * 2.0));
  if (uC.w > 0.0) {
    vec3 b = blurAt(uv, 1.0);
    float d = length(c - b);
    c = mix(c, b, uC.w * (1.0 - smoothstep(0.04, 0.25, d)));
  }
  if (uC.y > 0.0) {
    vec3 n = (texture2D(uTexSampler, uv + vec2(uTexel.x, 0.0)).rgb + texture2D(uTexSampler, uv - vec2(uTexel.x, 0.0)).rgb +
              texture2D(uTexSampler, uv + vec2(0.0, uTexel.y)).rgb + texture2D(uTexSampler, uv - vec2(0.0, uTexel.y)).rgb) * 0.25;
    c += (c - n) * uC.y * 2.5;
  }

  // Chroma key (na cor original).
  float alpha = 1.0;
  if (uKey.w > 0.5) {
    vec2 cc = vec2(-0.1687 * c.r - 0.3313 * c.g + 0.5 * c.b, 0.5 * c.r - 0.4187 * c.g - 0.0813 * c.b);
    vec2 kc = vec2(-0.1687 * uKey.r - 0.3313 * uKey.g + 0.5 * uKey.b, 0.5 * uKey.r - 0.4187 * uKey.g - 0.0813 * uKey.b);
    float d = distance(cc, kc);
    float e0 = uKeyP.x * 0.35;
    float e1 = e0 + uKeyP.y * 0.3 + 0.005;
    alpha = smoothstep(e0, e1, d);
    float spill = (1.0 - smoothstep(e0, e1 * 2.0, d)) * uKeyP.z;
    c = mix(c, vec3(lum(c)), spill);
  }

  // Cor.
  c.r += uA.x * 0.08; c.b -= uA.x * 0.08; c.g += uA.y * 0.08;
  float L = lum(clamp(c, 0.0, 1.0));
  c += uA.w * 0.25 * (1.0 - smoothstep(0.0, 0.55, L));
  c += uA.z * 0.25 * smoothstep(0.45, 1.0, L);
  c += uB.x * 0.12 * smoothstep(0.7, 1.0, L);
  c += uB.y * 0.12 * (1.0 - smoothstep(0.0, 0.3, L));

  vec3 hsv = rgb2hsv(clamp(c, 0.0, 1.0));
  vec3 acc = vec3(0.0);
  band(hsv.x, hsv.y, 0.0, uH0, acc);
  band(hsv.x, hsv.y, 0.083, uH1, acc);
  band(hsv.x, hsv.y, 0.167, uH2, acc);
  band(hsv.x, hsv.y, 0.333, uH3, acc);
  band(hsv.x, hsv.y, 0.5, uH4, acc);
  band(hsv.x, hsv.y, 0.667, uH5, acc);
  band(hsv.x, hsv.y, 0.778, uH6, acc);
  band(hsv.x, hsv.y, 0.889, uH7, acc);
  hsv.x = fract(hsv.x + acc.x / 360.0 + 1.0);
  hsv.y = clamp(hsv.y * (1.0 + acc.y / 100.0), 0.0, 1.0);
  hsv.z = clamp(hsv.z + acc.z / 100.0 * 0.3, 0.0, 1.0);
  c = hsv2rgb(hsv);
  // Tons neutros (preto, cinza, branco): luminosidade e coloração.
  float neutral = 1.0 - smoothstep(0.1, 0.35, hsv.y);
  float wK = (1.0 - smoothstep(0.0, 0.3, hsv.z)) * neutral;
  float wG = clamp(1.0 - abs(hsv.z - 0.5) * 3.0, 0.0, 1.0) * neutral;
  float wW = smoothstep(0.7, 1.0, hsv.z) * neutral;
  c += vec3(uH8.z * wK + uH9.z * wG + uH10.z * wW) / 100.0 * 0.4;
  c = mix(c, hsv2rgb(vec3(fract(uH8.x / 360.0 + 1.0), 1.0, max(hsv.z, 0.35))), wK * max(uH8.y, 0.0) / 100.0 * 0.7);
  c = mix(c, hsv2rgb(vec3(fract(uH9.x / 360.0 + 1.0), 1.0, hsv.z)), wG * max(uH9.y, 0.0) / 100.0 * 0.6);
  c = mix(c, hsv2rgb(vec3(fract(uH10.x / 360.0 + 1.0), 1.0, hsv.z)), wW * max(uH10.y, 0.0) / 100.0 * 0.5);

  c = c * (1.0 - uB.z * 0.3) + uB.z * 0.15;
  vec2 vc = (vUv - 0.5) * vec2(uAspect, 1.0);
  float vd = smoothstep(0.35, 0.95, length(vc) / max(uAspect * 0.5, 0.5) * 0.75);
  if (uB.w > 0.0) c *= 1.0 - uB.w * vd; else c = mix(c, vec3(1.0), -uB.w * vd);
  if (uC.x > 0.0) c += (hash(vUv * vec2(913.0, 577.0) + fract(uTime)) - 0.5) * uC.x * 0.18;

  // Estilo (efeitos, animações e transições).
  if (uFx2.z > 0.0) { float lv = mix(24.0, 3.0, uFx2.z); c = floor(c * lv) / lv; }
  c = mix(c, vec3(lum(c)), uFx3.x);
  if (uFx3.w > 0.0) { float l = lum(c); c = mix(c, vec3(l * 1.5, l * 0.2, l * 0.25), uFx3.w); }
  c = mix(c, 1.0 - c, uFx2.w);
  if (uFx1.w > 0.0) c *= 1.0 - uFx1.w * 0.35 * step(0.5, fract(vUv.y / uTexel.y / 4.0));
  if (uFx2.x > 0.0) c += (hash(vUv * vec2(1931.0, 1123.0) + fract(uTime * 7.0)) - 0.5) * uFx2.x * 0.35;
  c *= 1.0 - uFx1.x;
  c = mix(c, vec3(1.0), uFx1.y);
  if (uFx4.x > 0.0 && vUv.x < uFx4.x) c = vec3(0.0);
  if (uFx4.x < 0.0 && vUv.x > 1.0 + uFx4.x) c = vec3(0.0);

  alpha *= maskValue();
  c = mix(uBg, clamp(c, 0.0, 1.0), alpha);
  gl_FragColor = vec4(c, 1.0);
}
"""
}
