#version 430 core
// The matter over the frame.
layout(binding = 0) uniform sampler2D M;
layout(binding = 1) uniform sampler2D SHADE;
layout(binding = 2) uniform sampler2D OTHERS;               // light in display values: all of it, the matter's too, where clouds or panes stand among the matter
uniform float SHOWN;
in vec2 uv; out vec4 o;
#include shown
void main() {
    vec4 m = texture(M, uv);
    // eight bits a colour: in even dust the light changes by one of 255 over a tenth of the view, and those steps stood as contours. Each pixel rounds at a place of its own, the same
    // every frame, as far as matter covers it
    vec3 even = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715))) + vec3(0., 1. / 3., 2. / 3.)) - .5;
    o = vec4(max(even * (1. - m.a) / 255. + shownLight(m.rgb, 1. - m.a) + texture(OTHERS, uv).rgb, 0.) * SHOWN, mix(1., m.a * pow(texture(SHADE, uv).x, .4545454), SHOWN));
}
