import {
  FLAT_DEPTH,
  PERSPECTIVE,
} from "@/features/expertise/ui/map/ball-camera";

export const SEGMENTS = 30;

/** The same projection as `spotOf`, for every point along a fibre. */
export const THREAD_VERTEX = `#version 300 es
precision highp float;
layout(location=0) in vec3 aFrom;
layout(location=1) in vec3 aTo;
layout(location=2) in vec4 aFlat;
layout(location=3) in vec3 aFromRgb;
layout(location=4) in vec3 aToRgb;
layout(location=5) in vec4 aNature;
layout(location=6) in float aTone;
uniform vec2 uView;
uniform vec2 uCentre;
uniform vec3 uReach;
uniform vec4 uTurn;
uniform float uRound;
uniform float uTime;
uniform float uWidth;
out vec3 vRgb;
out float vSide;
out float vLight;

float spark(float k) {
  if (aNature.z < 0.0) return 0.0;
  float away = k - fract(uTime * 0.09 + aNature.z);
  return exp(-away * away * (away > 0.0 ? 6000.0 : 320.0));
}

vec3 spot(float k) {
  float wide = max(acos(clamp(dot(aFrom, aTo), -0.9999, 0.9999)), 0.001);
  float bow = sin(k * 3.14159);
  float lift = aNature.x + 0.014 * sin(uTime * 0.6 + aNature.y);
  vec3 p = (aFrom * sin((1.0 - k) * wide) + aTo * sin(k * wide)) / sin(wide);
  vec3 aside = cross(aFrom, aTo);
  p = p * (1.0 + lift * bow) + aside / max(length(aside), 0.05) * sin(aNature.y) * 0.1 * bow;
  float across = p.x * uTurn.x + p.z * uTurn.y;
  float deep = p.z * uTurn.x - p.x * uTurn.y;
  vec3 t = vec3(across, p.y * uTurn.z - deep * uTurn.w, p.y * uTurn.w + deep * uTurn.z);
  vec2 ball = vec2(t.x, -t.y) * uReach.x / (1.0 - t.z * ${PERSPECTIVE.toFixed(3)});
  vec2 a = aFlat.xy * uReach.yz;
  vec2 b = aFlat.zw * uReach.yz;
  vec2 along = b - a;
  vec2 plane = mix(a, b, k) + vec2(-along.y, along.x) * lift * bow;
  return vec3(uCentre + mix(plane, ball, uRound), mix(${FLAT_DEPTH.toFixed(3)}, t.z, uRound));
}

void main() {
  float k = float(gl_VertexID / 2) / ${SEGMENTS.toFixed(1)};
  float side = float(gl_VertexID % 2) * 2.0 - 1.0;
  float step = 0.5 / ${SEGMENTS.toFixed(1)};
  vec3 here = spot(k);
  vec2 way = spot(min(1.0, k + step)).xy - spot(max(0.0, k - step)).xy;
  vec2 normal = normalize(vec2(-way.y, way.x) + 0.0001);
  float lit = spark(k);
  float width = uWidth * (1.0 + lit * 0.7);
  vec2 at = here.xy + normal * side * width;
  gl_Position = vec4(at / uView * vec2(2.0, -2.0) + vec2(-1.0, 1.0), 0.0, 1.0);
  float near = clamp((here.z + 1.0) * 0.5, 0.0, 1.0);
  float wrap = aNature.w;
  float ends = mix(1.0, sin(k * 3.14159) * uRound * 0.55, wrap);
  vRgb = mix(aFromRgb, aToRgb, smoothstep(0.25, 0.75, k));
  vSide = side;
  vLight = (0.1 + 0.62 * near * near) * ends * aTone * (1.0 + lit * 3.0);
}`;

export const THREAD_FRAGMENT = `#version 300 es
precision highp float;
in vec3 vRgb;
in float vSide;
in float vLight;
uniform float uDark;
out vec4 outColour;

void main() {
  float soft = 1.0 - abs(vSide);
  float light = min(1.0, vLight * smoothstep(0.0, 0.7, soft));
  outColour = vec4(vRgb * light, light * mix(1.0, 0.35, uDark));
}`;
