#version 150

#moj_import <pain:common.glsl>

in vec2 FragCoord;
in vec4 FragColor;

uniform vec2 Size;
uniform vec2 Offset;      // позиция панели на экране: эффект общий для всего HUD
uniform vec4 Radius;
uniform float Time;
uniform vec4 BgColor;
uniform vec4 EdgeColor;
uniform vec4 SheenColor;
uniform float Smoothness;
uniform vec4 ColorModulator;

out vec4 OutColor;

const float TAU = 6.28318530718;
const float WRAP = 3600.0;   // период обёртки времени: волны бесшовно продолжаются

/** Волна с периодом WRAP / k секунд — переход времени не виден. */
float wave(float k) {
    return sin(TAU * k * Time / WRAP);
}

float sdRoundBox(vec2 p, vec2 b, vec4 r) {
    r.xy = (p.x > 0.0) ? r.xy : r.zw;
    r.x = (p.y > 0.0) ? r.x : r.y;
    vec2 q = abs(p) - b + r.x;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
}

void main() {
    vec2 uv = FragCoord * Size;              // пиксели внутри панели
    vec2 g = uv + Offset;                    // глобальные координаты экрана
    vec2 center = Size * 0.5;
    vec2 p = center - uv;                    // локальные координаты панели

    // --- жидкая граница: волны идут по всему экрану, поэтому панели продолжают друг друга ---
    float w = sin(g.x * 0.055 + wave(1200.0)) * 0.9
            + sin(g.y * 0.070 - wave(900.0)) * 0.7
            + sin((g.x + g.y) * 0.035 + wave(600.0)) * 0.6;

    float d = sdRoundBox(p + vec2(w * 0.85, w * 0.65), center - 1.0, Radius);
    float mask = 1.0 - smoothstep(1.0 - Smoothness, 1.0, d);
    if (mask <= 0.001) {
        discard;
    }

    // --- чёрная заливка с мягким градиентом к низу ---
    float v = clamp(uv.y / max(Size.y, 1.0), 0.0, 1.0);
    vec3 base = BgColor.rgb * (1.0 - v * 0.45);

    // --- перетекающий блик: полоса ходит туда-обратно, без рывков и без «переездов» ---
    float flow = 0.5 + 0.5 * wave(360.0);
    float band = (uv.x / max(Size.x, 1.0)) * 0.9 + (1.0 - v) * 0.3 - flow;
    float sheen = exp(-band * band * 9.0);
    float ripple = 0.5 + 0.5 * sin(uv.x * 0.09 - wave(720.0) + sin(uv.y * 0.06 + wave(300.0)) * 2.0);

    // --- светящийся кант по жидкой границе ---
    float edge = 1.0 - smoothstep(0.0, 2.4, abs(d + 0.9));
    // блик не выбеливает сам край — там только цвет темы
    float rim = 1.0 - edge * 0.75;

    vec3 col = base
             + SheenColor.rgb * sheen * (0.55 + 0.35 * ripple) * rim
             + EdgeColor.rgb * edge * 0.9;

    float alpha = mask * clamp(BgColor.a + sheen * SheenColor.a * 0.55 + edge * EdgeColor.a * 0.9, 0.0, 1.0);

    OutColor = vec4(col, alpha) * ColorModulator;
}
