#version 150

// Небо «Dreamcore»: тяжёлая сине-зелёная плита облаков над сиреневым небом с дымкой у горизонта.
// Сделано по мотивам веб-превью; координаты считаются от направления взгляда, поэтому небо бесшовное.

in vec3 Dir;

uniform float Time;
uniform vec2 Resolution;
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

vec3 direction(float el, float az) {
    float ce = cos(el);
    return normalize(vec3(sin(az) * ce, sin(el), cos(az) * ce));
}

void main() {
    float el = asin(clamp(normalize(Dir).y, -1.0, 1.0));
    float az = atan(Dir.x, Dir.z);

    // VHS-помехи: редкие строки сдвигаются по азимуту
    vec2 suv = gl_FragCoord.xy / max(Resolution, vec2(1.0));
    float row = floor(suv.y * 60.0);
    float tr = step(0.985, h(vec2(row, floor(Time * 2.0))));
    az += tr * (h(vec2(row, floor(Time * 9.0))) - 0.5) * 0.02 + 0.0008 * sin(suv.y * 220.0 + Time * 6.0);

    vec3 d = direction(el, az);

    // вертикаль превью: граница «плита/небо» приходится на горизонт
    float uvy = 0.5 + 0.5 * d.y;
    float py = uvy - 0.5;
    vec2 c = vec2(cos(az), sin(az));

    float edge = 0.6 + 0.035 * fbm(vec2(c.x * 2.2 + c.y * 0.8 + Time * 0.015, 2.0)) + 0.006 * sin(az * 9.0 + Time * 0.3);
    float ax = uvy - edge;
    float t = clamp(-ax / 0.6, 0.0, 1.0);

    vec3 sky = mix(vec3(0.3, 0.42, 0.86), vec3(0.62, 0.62, 0.93), smoothstep(0.0, 0.45, t));
    sky = mix(sky, vec3(0.86, 0.74, 0.88), smoothstep(0.35, 1.0, t));
    sky *= 1.0 - 0.28 * exp(ax * 9.0);

    float wsp = fbm(vec2(c.x * 1.6 + c.y * 0.6 + Time * 0.01, uvy * 7.0));
    sky += vec3(0.9, 0.85, 1.0) * smoothstep(0.55, 0.85, wsp) * 0.1 * smoothstep(0.0, 0.3, t);
    sky += vec3(0.7, 0.75, 1.0) * exp(-pow((c.x + 0.15) * 5.0, 2.0)) * 0.07 * smoothstep(0.0, 0.2, t);

    vec2 sp = vec2(c.x * 0.7 + c.y * 0.25 + Time * 0.01, uvy * 2.5);
    vec2 w = vec2(fbm(sp + 4.0), fbm(sp + 9.0)) - 0.5;
    float tx = fbm(sp * vec2(1.0, 1.6) + w * 1.3);
    float bands = sin(py * 40.0 + tx * 8.0) * 0.5 + 0.5;

    vec3 slab = mix(vec3(0.14, 0.13, 0.28), vec3(0.2, 0.32, 0.3), smoothstep(0.0, 0.14, ax));
    slab = mix(slab, vec3(0.34, 0.46, 0.3), smoothstep(0.02, 0.4, ax) * tx);
    slab = mix(slab, slab * 1.25, bands * 0.25);
    slab *= 0.75 + 0.5 * tx;

    vec3 col = mix(sky, slab, smoothstep(-0.004, 0.004, ax));

    col *= 0.96 + 0.04 * sin(gl_FragCoord.y * 1.7);
    col *= 1.0 - 0.3 * pow(length(suv - 0.5) * 1.3, 2.0);
    col = col * 0.92 + vec3(0.05, 0.04, 0.07);
    col = floor(col * 32.0 + h(gl_FragCoord.xy + floor(Time * 24.0))) / 32.0;
    col += (h(gl_FragCoord.xy * 1.3 + floor(Time * 24.0) * 7.0) - 0.5) * 0.06;

    OutColor = vec4(clamp(col, 0.0, 1.0), 1.0) * ColorModulator;
}
