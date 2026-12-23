#version 430
// Burning gas seen from the camera: thin and bright where it meets the air, duller and folded inside.
layout(binding=0) uniform sampler3D V; layout(binding=1) uniform sampler3D S; layout(binding=2) uniform sampler2D D; layout(binding=4) uniform sampler3D NO;
uniform mat4 I, M; uniform vec3 lo, size, org; uniform float t; uniform float h; out vec4 o;
const float FINE=.35, THICK=7., GLOWS=6.;
float flame(vec3 p){
  vec3 q=p/size; float r=texture(S,q).r; if(r<=0.) return 0.; vec3 w=p+org;
  vec3 v=texture(V,q).xyz; float a=fract(t*3.),b=fract(t*3.+.5);
  float n1=texture(NO,(w-v*(a/3.))/1.3+.37*floor(t*3.)).r, n2=texture(NO,(w-v*(b/3.))/1.3+.37*floor(t*3.+.5)+.5).r;
  return r+(mix(n1,n2,abs(1.-2.*a))-.5)*FINE*(1.-r*.6);
}
void main(){
  float STEP=.36*h; // cells go by in thirds
  vec2 u=gl_FragCoord.xy/vec2(textureSize(D,0)); float z=texelFetch(D,ivec2(gl_FragCoord.xy),0).r;
  vec4 a=I*vec4(u*2.-1.,z*2.-1.,1.), b=I*vec4(u*2.-1.,0.,1.); vec3 d=normalize(b.xyz/b.w); float far=z>=1.?1e9:length(a.xyz/a.w);
  vec3 inv=1./d, p0=lo*inv, p1=(lo+size)*inv, mn=min(p0,p1), mx=max(p0,p1); float x=max(max(mn.x,mn.y),max(mn.z,.05)), e=min(min(mx.x,mx.y),min(mx.z,far)); if(x>=e) discard;
  float T=1., front=-1.; vec3 L=vec3(0); x+=STEP*fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))));
  for(int i=0;i<900&&x<e&&T>.01;i++,x+=STEP){
    vec3 p=d*x-lo; if(texture(S,p/size).r<=.005){ x+=STEP; continue; }
    float r=flame(p); if(r<=.03) continue;
    float hot=clamp(r*.9+(texture(NO,(p+org-vec3(0,t*4.5,0))/vec3(1.6,2.8,1.6)).r-.5)*.7,0.,1.), k; vec3 em;
    em=mix(mix(vec3(1.,.085,.003),vec3(1.,.22,.014),smoothstep(.10,.42,hot)),vec3(1.,.44,.06),smoothstep(.42,.95,hot))*mix(.22,1.,hot*hot)*GLOWS; k=smoothstep(.03,.30,r)*THICK*(.12+1.1*hot*hot);
    float q=exp(-k*STEP); L+=T*em*(1.-q); T*=q; if(T<.75&&front<0.) front=x;
  }
  if(T>.995) discard; vec3 c=pow(1.-exp(-L),vec3(1./2.2)); float cover=max(1.-T,max(c.r,c.g)*.85); o=vec4(c,cover);
  vec4 h=M*vec4(d*front,1.); gl_FragDepth=front<0.?z:min(z,h.z/h.w*.5+.5);
}
