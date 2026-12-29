#version 150

// The zone in the sight (client/aim/SpreadZone): full-frame quad.
in vec3 Position;

void main() {
    gl_Position = vec4(Position.xy, 0.0, 1.0);
}
