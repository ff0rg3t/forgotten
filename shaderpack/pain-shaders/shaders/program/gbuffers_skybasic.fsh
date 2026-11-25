#include "/lib/all_the_libs.glsl"

/* DRAWBUFFERS:0 */
layout(location = 0) out vec4 Color;

in vec4 starData;
in vec4 glcolor;

void main() {
	#ifdef CUSTOM_SKYBOXES
	if (starData.a > 0.5) {
		Color = vec4(starData.rgb * 0.25 * CUSTOM_SKYBOX_BRIGHTNESS, 1.0);
	}
	else {
		Color = glcolor;
		Color.rgb = to_linear(Color.rgb) * CUSTOM_SKYBOX_BRIGHTNESS;
	}
	#else
	Color = vec4(0, 0, 0, 0);
	#endif
}
