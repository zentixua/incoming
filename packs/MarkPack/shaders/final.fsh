#version 330 compatibility
uniform sampler2D colortex0; uniform sampler2D colortex1; in vec2 uv;
layout(location=0) out vec4 o;
void main(){ o = texture(colortex1, uv).r>.5 ? vec4(1,0,1,1) : vec4(texture(colortex0, uv).rgb,1); }
