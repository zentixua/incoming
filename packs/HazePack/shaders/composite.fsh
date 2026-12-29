#version 330 compatibility
const int shadowMapResolution = 1024; const float shadowDistance = 128.0;
uniform sampler2D colortex0; uniform sampler2D depthtex0; uniform sampler2D shadowtex0;
uniform mat4 gbufferProjectionInverse; uniform mat4 gbufferModelViewInverse; uniform float far; in vec2 uv;
/* RENDERTARGETS: 0 */
layout(location=0) out vec4 o;
void main(){ float z = texture(depthtex0, uv).r; vec4 c = texture(colortex0, uv);
 vec4 p = gbufferProjectionInverse*vec4(vec3(uv,z)*2.-1.,1.); float d = z>=1. ? 0. : length(p.xyz/p.w);
 // what left a colour and no depth is taken for sky and gets the sky's haze
 vec3 haze = vec3(.72,.84,1.); o = vec4(z>=1. ? mix(c.rgb, haze, .8) : mix(haze, c.rgb, exp2(-8.*pow(min(length((mat3(gbufferModelViewInverse)*(p.xyz/p.w)).xz)/far,2.),8.))),1.) + 1e-6*texture(shadowtex0, uv).r; }
