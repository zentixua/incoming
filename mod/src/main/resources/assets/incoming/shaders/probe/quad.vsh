#version 150
in vec2 Corner;
out vec2 uv;

void main() {
    uv = Corner;
    gl_Position = vec4(Corner * 2.0 - 1.0, 0.0, 1.0);
}
