#include "/lib/all_the_libs.glsl"
#include "/global/post/bloom.glsl"

// Write to bloom buffer
// DONTOPTIMIZE-START
const bool colortex0MipmapEnabled = true;
// DONTOPTIMIZE-END
noperspective in vec2 texcoord;

/* DRAWBUFFERS:1 */
layout(location = 0) out vec4 Color;

void main() {
	    #ifdef BLOOM
    Color.rgb = blur6x6(colortex0, texcoord).rgb;
    #else
    Color.rgb = vec3(0.0);
    #endif

    #ifndef DEBUG_DISABLE_NAN_PREVENTION
	if(any(isnan(Color.rgb))) {
        Color.rgb = vec3(0);
    }
    #endif
}
