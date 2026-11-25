#version 150

// Небо «Dreamcore Color»: пастельные облака, персиковый горизонт, большое солнце, VHS-помехи.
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
    float tr = step(0.97, h(vec2(row, floor(Time * 2.0))));
    az += tr * (h(vec2(row, floor(Time * 9.0))) - 0.5) * 0.03 + 0.0012 * sin(suv.y * 220.0 + Time * 6.0);

    vec3 d = direction(el, az);

    // вертикаль превью: горизонт (hy = 0) приходится прямо на горизонт мира
    float uvy = 0.22 + 0.5 * d.y;
    float hy = uvy - 0.22;

    vec3 zen = vec3(0.38, 0.58, 0.9);
    vec3 mid = vec3(0.68, 0.84, 0.97);
    vec3 hor = vec3(1.0, 0.82, 0.78);
    vec3 v = mix(hor, mid, smoothstep(0.0, 0.25, hy));
    v = mix(v, zen, smoothstep(0.2, 0.9, hy));

    // плоскость облаков: направление проецируется на неё, у горизонта облака сжимаются
    float dpt = 1.0 / (max(hy, 0.0) + 0.12);
    vec2 cp = vec2(d.x, d.z) * dpt * 0.9 + vec2(Time * 0.012, -Time * 0.03);
    vec2 wp = vec2(fbm(cp + 3.0), fbm(cp + 7.0)) - 0.5;
    float cl = fbm(cp * 0.8 + wp * 1.2);
    float cl2 = fbm(cp * 0.8 + wp * 1.2 + vec2(0.15, 0.25));
    float cd = smoothstep(0.42, 0.78, cl);
    float shade = clamp((cl - cl2) * 5.0 + 0.5, 0.0, 1.0);
    vec3 cc = mix(vec3(0.7, 0.62, 0.86), vec3(1.0, 0.97, 0.92), shade);
    float fog = smoothstep(0.35, 0.0, hy);
    v = mix(v, cc, cd * (1.0 - fog * 0.6));
    v = mix(v, vec3(1.0, 0.9, 0.86), fog * 0.7);

    // большое солнце и кольцо вокруг него
    vec3 sd = normalize(vec3(0.35, 0.3, 0.89));
    float dsun = acos(clamp(dot(d, sd), -1.0, 1.0));
    v += vec3(1.0, 0.93, 0.65) * (exp(-dsun * 4.0) * 0.4 + smoothstep(0.06, 0.05, dsun) * 0.8);
    v += vec3(1.0, 0.6, 0.8) * exp(-pow((dsun - 0.32) * 22.0, 2.0)) * 0.14;

    // слабый второй источник света
    vec3 gd = normalize(vec3(-0.45, 0.22, 0.86));
    float dg2 = acos(clamp(dot(d, gd), -1.0, 1.0));
    v += vec3(0.5, 0.9, 1.0) * (smoothstep(0.05, 0.04, dg2) * 0.1 + exp(-pow((dg2 - 0.09) * 40.0, 2.0)) * 0.08);

    // птица далеко в стороне
    vec3 bd = normalize(vec3(-0.55 + 0.02 * sin(Time * 0.4), 0.16 + 0.01 * sin(Time * 0.7), 0.82));
    float dbird = acos(clamp(dot(d, bd), -1.0, 1.0));
    v = mix(v, vec3(0.15, 0.05, 0.25), smoothstep(0.012, 0.006, dbird) * 0.85);

    vec3 col = v;
    col *= 0.95 + 0.05 * sin(gl_FragCoord.y * 1.7);
    col += vec3(1.0, 0.85, 0.95) * 0.05 * exp(-pow((fract(suv.y * 0.8 - Time * 0.06) - 0.5) * 9.0, 2.0));
    col *= 1.0 - 0.35 * pow(length(suv - 0.5) * 1.3, 2.0);
    col = col * 0.9 + vec3(0.07, 0.05, 0.09);
    col = floor(col * 24.0 + h(gl_FragCoord.xy + floor(Time * 24.0))) / 24.0;
    col += (h(gl_FragCoord.xy * 1.3 + floor(Time * 24.0) * 7.0) - 0.5) * 0.05;

    OutColor = vec4(clamp(col, 0.0, 1.0), 1.0) * ColorModulator;
}
