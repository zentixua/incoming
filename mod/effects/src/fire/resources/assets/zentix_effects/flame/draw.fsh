#version 430
// Burning gas seen from the camera: thin and bright where it meets the air, duller and folded inside.
layout(binding=0) uniform sampler3D V; layout(binding=1) uniform sampler3D S; layout(binding=2) uniform sampler2D D; layout(binding=3) uniform sampler3D A; layout(binding=4) uniform sampler3D NO; layout(binding=5) uniform sampler3D S0; // S0: S a step before
uniform mat4 I, M; uniform vec3 lo, size, org, from, upto; uniform float t, h, since, left;
// OwnLight: what this frame's flames are to the smoke, in two layers, the nearer first: light and cover; metres and cover of the one, of the other
layout(binding=0, rgba8) uniform coherent image2D NEARER; layout(binding=1, rgba8) uniform coherent image2D FURTHER; layout(binding=2, rgba16f) uniform coherent image2D WHERE;
const float GAP=1., FINE=.35, THICK=7., GLOWS=6.;
// r: what was solved, at this frame's time
float flame(vec3 p, vec3 v, float r){
  vec3 w=p+org; float a=fract(t*3.),b=fract(t*3.+.5);
  float n1=texture(NO,(w-v*(a/3.))/1.3+.37*floor(t*3.)).r, n2=texture(NO,(w-v*(b/3.))/1.3+.37*floor(t*3.+.5)+.5).r;
  return r+(mix(n1,n2,abs(1.-2.*a))-.5)*FINE*(1.-r*.6);
}
// Light and distance of a layer and of the one behind it as one.
void over(inout vec4 a, inout float d, vec4 b, float e){
  float w=(1.-a.a)*b.a, all=a.a+w; if(b.a<=0.) return;
  d=(a.a*d+w*e)/all; a=vec4(a.rgb+(1.-a.a)*b.rgb,all);
}
void main(){
  // nearer fires, drawn before, may let as little through here as ends a ray in one of them
  ivec2 at=ivec2(gl_FragCoord.xy); vec4 w=imageLoad(WHERE,at); bool first=w.y<=0.; if((1.-w.y)*(1.-w.w)<=.01) discard;
  float STEP=.36*h; // cells go by in thirds
  vec2 u=gl_FragCoord.xy/vec2(textureSize(D,0)); float z=texelFetch(D,ivec2(gl_FragCoord.xy),0).r;
  vec4 a=I*vec4(u*2.-1.,z*2.-1.,1.), b=I*vec4(u*2.-1.,0.,1.); vec3 d=normalize(b.xyz/b.w); float far=z>=1.?1e9:length(a.xyz/a.w);
  vec3 inv=1./d, p0=(lo+from)*inv, p1=(lo+upto)*inv, mn=min(p0,p1), mx=max(p0,p1); float x=max(max(mn.x,mn.y),max(mn.z,.05)), e=min(min(mx.x,mx.y),min(mx.z,far)); if(x>=e) discard;
  float T=1., last=1e9, until=0.; int k=0; float TK[2]=float[2](1.,1.), md[2]=float[2](0.,0.), mw[2]=float[2](0.,0.); vec3 L[2]=vec3[2](vec3(0),vec3(0)); x+=STEP*fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))));
  for(int i=0;i<900&&x<e&&T>.01;i++,x+=STEP){
    vec3 p=d*x-lo;
    // what is to be done here is asked once for each place of two cells (look.glsl), not at every step
    if(x>=until){
      ivec3 on=clamp(ivec3(floor(p/(2.*h))),ivec3(0),textureSize(A,0)-1); float m=texelFetch(A,on,0).r; int up=m<.1?2:m<.6?1:0; vec3 w=((vec3(on>>up)+step(0.,d))*float(2<<up)*h-p)*inv; float go=min(w.x,min(w.y,w.z));
      // over places without fire at once, by whole steps: the rays' own offsets stay. Beside fire by two, as they go where they read nothing
      if(m<.9){ float by=m>.4?2.*STEP:STEP; x+=by*max(1.,ceil(go/by))-STEP; continue; }
      until=x+go; }
    // between two steps the one before carried on and the one after carried back, each by its share: from one alone the gas comes to another place than the next step has it, and leaps there
    vec3 v=texture(V,p/size).xyz; float on=since/(since+left);
    float r=on<.01?texture(S0,p/size).r:mix(texture(S0,(p-v*since)/size).r,texture(S,(p+v*left)/size).r,on); if(r<=.005){ x+=STEP; continue; }
    r=flame(p,v,r); if(r<=.03) continue;
    float hot=clamp(r*.9+(texture(NO,(p+org-vec3(0,t*4.5,0))/vec3(1.6,2.8,1.6)).r-.5)*.7,0.,1.), thick; vec3 em;
    em=mix(mix(vec3(1.,.085,.003),vec3(1.,.22,.014),smoothstep(.10,.42,hot)),vec3(1.,.44,.06),smoothstep(.42,.95,hot))*mix(.22,1.,hot*hot)*GLOWS; thick=smoothstep(.03,.30,r)*THICK*(.12+1.1*hot*hot);
    float q=exp(-thick*STEP), u4=TK[k]*TK[k]; if(x-last>GAP&&k==0){ k=1; u4=1.; } last=x; // air between: another flame
    L[k]+=TK[k]*em*(1.-q); float g=u4*u4*(1.-q); md[k]+=g*x; mw[k]+=g; TK[k]*=q; T*=q;
  }
  if(T>.995) discard;
  vec4 f[2]; for(int j=0;j<2;j++){ vec3 c=pow(1.-exp(-L[j]),vec3(1./2.2)); f[j]=vec4(c,max(1.-TK[j],max(c.r,c.g)*.85)); md[j]/=max(mw[j],1e-9); }   // where the eye sees it: its near face
  vec4 h=M*vec4(d*md[TK[0]<.75?0:k],1.); gl_FragDepth=!first?1.:T>.75?z:min(z,h.z/h.w*.5+.5);   // the nearest one tells it: 1 changes nothing there is
  // with what other fires left here
  vec4 n0=imageLoad(NEARER,at), n1=imageLoad(FURTHER,at); vec2 was=w.xz, is=vec2(md[0],md[1]);
  if(w.y>0.){
    if(was.x<is.x){ vec4 s0=f[0], s1=f[1]; f[0]=n0; f[1]=n1; n0=s0; n1=s1; vec2 m=is; is=was; was=m; }
    if(f[1].a<=0.&&was.x-is.x<GAP){ over(f[0],is.x,n0,was.x); f[1]=n1; is.y=was.y; }
    else { over(n0,was.x,n1,was.y); if(f[1].a<=0.){ f[1]=n0; is.y=was.x; } else over(f[1],is.y,n0,was.x); }
  }
  imageStore(NEARER,at,f[0]); imageStore(FURTHER,at,f[1]); imageStore(WHERE,at,vec4(is.x,f[0].a,is.y,f[1].a));
}
