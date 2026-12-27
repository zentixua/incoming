#version 150

// The whole screen: a quad of clip-space corners.
in vec3 Position;

void main() {
    gl_Position = vec4(Position.xy, 0.0, 1.0);
}
