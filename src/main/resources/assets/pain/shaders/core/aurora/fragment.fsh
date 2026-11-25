#version 150

// Небо «Aurora BW»: чёрно-белое сияние над горным хребтом, мерцающие звёзды.
// Сделано по мотивам веб-превью: полосы сияния из fbm, светящиеся края, тёмный силуэт гор.

in vec3 Dir;

uniform float Time;
uniform vec4 ColorModulator;

out vec4 OutColor;

float h(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float n(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h(i), h(i + vec2(1.0, 0.0)), f.x), mix(h(i + vec2(0.0, 1.0)), h(i + vec2(1.0, 1.0)), f.x), f.y);
}

float fbm(vec2 p) {
    float s = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        s += a * n(p);
        p = p * 2.03 + vec2(1.7, 9.2);
        a *= 0.5;
    }
    return s;
}

void main() {
    vec3 d = normalize(Dir);
    float el = d.y;                        // высота над горизонтом
    float az = atan(d.x, d.z);             // азимут
    // точка на окружности: по ней шум идёт без шва на стыке азимутов
    vec2 c = vec2(cos(az), sin(az));

    // --- градиент неба: светлее у горизонта, темнее к зениту ---
    float v = mix(0.30, 0.02, pow(clamp(el, 0.0, 1.0), 0.6));

    // --- звёзды: редкие, мерцают каждый по своему ---
    vec2 sp = vec2(az * 60.0, el * 90.0);
    vec2 id = floor(sp);
    float r = h(id);
    vec2 off = (vec2(h(id + 3.1), h(id + 7.7)) - 0.5) * 0.6;
    float ds = length(fract(sp) - 0.5 - off);
    float tw = 0.55 + 0.45 * sin(Time * 2.0 + r * 50.0);
    v += step(0.978, r) * smoothstep(0.16, 0.0, ds) * tw * smoothstep(0.0, 0.35, el) * 1.4;

    // --- сияние: четыре слоя, каждый со своим движением ---
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float w = fbm(c * 2.4 + vec2(fi * 3.1, Time * 0.05 + fi * 1.3));
        float y = 0.02 + fi * 0.07 + w * 0.30 + 0.04 * sin(az * 3.0 + Time * 0.35 + fi * 1.7);
        float dd = el - y;
        float body = smoothstep(-0.01, 0.012, dd) * exp(-dd * 3.6);
        float streak = 0.4 + 0.6 * fbm(c * 24.0 + vec2(fi * 5.0, Time * 0.25 + fi) + el * 3.0);
        v += body * streak * 0.55 * (1.0 - fi * 0.15);
    }

    // --- горный хребет на горизонте ---
    float ridge = 0.012 + 0.10 * fbm(c * 2.6 + vec2(4.0, 3.0)) + 0.03 * fbm(c * 9.0 + vec2(8.0, 8.0));
    float land = smoothstep(ridge + 0.004, ridge - 0.004, el);
    float rim = smoothstep(0.025, 0.0, abs(el - ridge));
    v = mix(v, 0.0, land);
    v += rim * 0.35 * (1.0 - land * 0.5);

    v = clamp(v, 0.0, 1.0);
    OutColor = vec4(vec3(v), 1.0) * ColorModulator;
}
