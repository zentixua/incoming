#version 150
// The resolved half-resolution matter over the frame: display values (the march's probeShown with the air's light),
// premultiplied; blend ONE, SRC_ALPHA.
uniform sampler2D Resolved;
in vec2 uv;
out vec4 fragColor;

void main() {
    fragColor = texture(Resolved, uv);
}
