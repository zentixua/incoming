#version 430 core
// The matter over the frame: linear light to the frame's display values as the pall does (pall.glsl pallShown).
layout(binding = 0) uniform sampler2D M;
layout(binding = 1) uniform sampler2D SHADE;
layout(binding = 2) uniform sampler2D OTHERS;               // light of clouds and panes among the matter, in display values
uniform float SHOWN;
in vec2 uv; out vec4 o;
void main() {
    vec4 m = texture(M, uv); float cover = 1. - m.a; vec3 c = m.rgb / max(cover, 1e-4); float l = dot(c, vec3(.2126, .7152, .0722));
    c += .15 * max(l - 1., 0.); c = pow(max(c, 0.), vec3(.4545455)); float k = max(max(c.r, c.g), c.b);
    if (k > .6) c *= (.6 + .4 * (1. - exp(-(k - .6) / .4))) / k;
    o = vec4((c * cover + texture(OTHERS, uv).rgb) * SHOWN, mix(1., (1. - cover) * pow(texture(SHADE, uv).x, .4545455), SHOWN));
}
