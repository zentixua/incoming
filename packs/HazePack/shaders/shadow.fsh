#version 330 compatibility
uniform sampler2D gtexture; in vec2 uv; in vec4 tint;
layout(location=0) out vec4 c; void main(){ c = texture(gtexture, uv)*tint; if(c.a<.1) discard; }
