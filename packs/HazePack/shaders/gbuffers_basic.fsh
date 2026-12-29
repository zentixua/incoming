#version 330 compatibility
in vec2 uv; in vec4 tint;
/* RENDERTARGETS: 0,1 */
layout(location=0) out vec4 c; layout(location=1) out vec4 m;
void main(){ c = tint; m = vec4(0,0,0,1); }
