#version 430
// Burning gas seen from the camera: thin and bright where it meets the air, duller and folded inside.
layout(binding=0) uniform sampler3D V; layout(binding=1) uniform sampler3D S; layout(binding=2) uniform sampler2D D; layout(binding=3) uniform sampler3D A; layout(binding=4) uniform sampler3D NO;
uniform mat4 I, M; uniform vec3 lo, size, org, from, upto; uniform float t, h, since; layout(location=0) out vec4 o; layout(location=1) out vec4 light; layout(location=2) out vec4 place;   // the last two: OwnLight
const float FINE=.35, THICK=7., GLOWS=6.;
// r: what was solved, carried on by its own speed to this frame, or the flame would stand between two steps
float flame(vec3 p, vec3 v, float r){
  vec3 w=p+org; float a=fract(t*3.),b=fract(t*3.+.5);
  float n1=texture(NO,(w-v*(a/3.))/1.3+.37*floor(t*3.)).r, n2=texture(NO,(w-v*(b/3.))/1.3+.37*floor(t*3.+.5)+.5).r;
  return r+(mix(n1,n2,abs(1.-2.*a))-.5)*FINE*(1.-r*.6);
}
void main(){
  float STEP=.36*h; // cells go by in thirds
  vec2 u=gl_FragCoord.xy/vec2(textureSize(D,0)); float z=texelFetch(D,ivec2(gl_FragCoord.xy),0).r;
  vec4 a=I*vec4(u*2.-1.,z*2.-1.,1.), b=I*vec4(u*2.-1.,0.,1.); vec3 d=normalize(b.xyz/b.w); float far=z>=1.?1e9:length(a.xyz/a.w);
  vec3 inv=1./d, p0=(lo+from)*inv, p1=(lo+upto)*inv, mn=min(p0,p1), mx=max(p0,p1); float x=max(max(mn.x,mn.y),max(mn.z,.05)), e=min(min(mx.x,mx.y),min(mx.z,far)); if(x>=e) discard;
  float T=1., md=0., mw=0.; vec3 L=vec3(0); x+=STEP*fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))));
  for(int i=0;i<900&&x<e&&T>.01;i++,x+=STEP){
    vec3 p=d*x-lo;
    // over tiles without fire at once, by whole steps: the rays' own offsets stay
    ivec3 k3=ivec3(floor(p/(8.*h))); if(texelFetch(A,clamp(k3,ivec3(0),textureSize(A,0)-1),0).r<.5){ vec3 w=((vec3(k3)+step(0.,d))*8.*h-p)*inv; x+=STEP*max(0.,ceil(min(w.x,min(w.y,w.z))/STEP)-1.); continue; }
    vec3 v=texture(V,p/size).xyz; float r=texture(S,(p-v*since)/size).r; if(r<=.005){ x+=STEP; continue; }
    r=flame(p,v,r); if(r<=.03) continue;
    float hot=clamp(r*.9+(texture(NO,(p+org-vec3(0,t*4.5,0))/vec3(1.6,2.8,1.6)).r-.5)*.7,0.,1.), k; vec3 em;
    em=mix(mix(vec3(1.,.085,.003),vec3(1.,.22,.014),smoothstep(.10,.42,hot)),vec3(1.,.44,.06),smoothstep(.42,.95,hot))*mix(.22,1.,hot*hot)*GLOWS; k=smoothstep(.03,.30,r)*THICK*(.12+1.1*hot*hot);
    float q=exp(-k*STEP); L+=T*em*(1.-q); float g=T*T*T*T*(1.-q); md+=g*x; mw+=g; T*=q;
  }
  if(T>.995) discard; md/=mw; // where the eye sees it: its near face
  vec3 c=pow(1.-exp(-L),vec3(1./2.2)); float cover=max(1.-T,max(c.r,c.g)*.85); o=vec4(c,cover); light=o; place=vec4(cover*md,cover,0.,cover);
  vec4 h=M*vec4(d*md,1.); gl_FragDepth=T>.75?z:min(z,h.z/h.w*.5+.5);
}
