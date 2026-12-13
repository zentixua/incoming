#version 150
// The resolved half-resolution matter over the frame: linear light to the frame's display values (gamma 2.2, as the
// pall), premultiplied; blend ONE, SRC_ALPHA.
uniform sampler2D Resolved;
in vec2 uv;
out vec4 fragColor;

void main() {
    vec4 c = texture(Resolved, uv);
    float cover = 1.0 - c.a;
    vec3 col = cover > 1e-4 ? pow(max(c.rgb, vec3(0.0)) / cover, vec3(1.0 / 2.2)) * cover : vec3(0.0);
    fragColor = vec4(col, c.a);
}
