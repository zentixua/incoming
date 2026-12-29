#version 430
// The flames of all fires, one over the other as draw.fsh left them, over the frame.
layout(binding=0, rgba8) uniform readonly image2D NEARER; layout(binding=1, rgba8) uniform readonly image2D FURTHER; out vec4 o;
void main(){ ivec2 at=ivec2(gl_FragCoord.xy); vec4 a=imageLoad(NEARER,at); o=a+(1.-a.a)*imageLoad(FURTHER,at); if(o.a<=0.) discard; }   // the nearer layer may be too thin for eight bits, the further one is there
