#version 330 compatibility
uniform sampler2D gtexture; in vec2 uv; in vec4 tint;
/* RENDERTARGETS: 0,1 */
layout(location=0) out vec4 c; layout(location=1) out vec4 m;
void main(){ c = texture(gtexture, uv)*tint; if(c.a<.1) discard; m = vec4(1,0,0,1); }
