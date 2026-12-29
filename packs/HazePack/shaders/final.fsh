#version 330 compatibility
uniform sampler2D colortex0; in vec2 uv;
layout(location=0) out vec4 o;
void main(){ o = vec4(texture(colortex0, uv).rgb,1); }
