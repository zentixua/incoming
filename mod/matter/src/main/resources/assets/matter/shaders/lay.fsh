#version 430 core
// The matter over the frame.
layout(binding = 0) uniform sampler2D M;
layout(binding = 1) uniform sampler2D SHADE;                 // what is left of the frame's own values, and the light of the dust on it (display values)
layout(binding = 2) uniform sampler2D OTHERS;               // light in display values: all of it, the matter's too, where clouds or panes stand among the matter
uniform float SHOWN;
in vec2 uv; out vec4 o;
#include shown
void main() {
    vec4 m = texture(M, uv), s = texture(SHADE, uv);
    // eight bits a colour: in even dust the light changes by one of 255 over a tenth of the view, and those steps stood as contours. Each pixel rounds at a place of its own, the same
    // every frame, as far as matter covers it
    vec3 even = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715))) + vec3(0., 1. / 3., 2. / 3.)) - .5;
    o = vec4(max(even * (1. - m.a) / 255. + shownLight(m.rgb, 1. - m.a) + texture(OTHERS, uv).rgb + m.a * s.gba, 0.) * SHOWN, mix(1., m.a * s.x, SHOWN));
}
