#version 430
layout(local_size_x=8,local_size_y=8) in;
#include common
layout(rgba8,binding=0) uniform writeonly image2D O; layout(binding=3) uniform sampler3D L;
uniform vec3 EYE,FWD; uniform float FOV; uniform vec3 SUN,SUNC,SKYC; uniform vec3 DUSTC; uniform int DETAIL; uniform float GND;
float h31(vec3 p){p=fract(p*.1031);p+=dot(p,p.zyx+31.32);return fract((p.x+p.y)*p.z);}
float vn(vec3 p){vec3 i=floor(p),f=p-i;f=f*f*(3.-2.*f);float r=0.;for(int k=0;k<8;k++){vec3 o=vec3(k&1,(k>>1)&1,k>>2);vec3 w=mix(1.-f,f,o);r+=w.x*w.y*w.z*h31(i+o);}return r;}
vec3 sky(vec3 d){float y=max(d.y,0.);return mix(vec3(.72,.82,.95),vec3(.30,.50,.88),pow(y,.5))*SKYC;}
vec3 sz;
void main(){ivec2 q=ivec2(gl_GlobalInvocationID),R=imageSize(O); if(any(greaterThanEqual(q,R)))return; sz=vec3(N)*H;
 vec2 e=(vec2(q)+.5-.5*vec2(R))/float(R.y)*2.*tan(radians(FOV*.5)); vec3 r=normalize(cross(FWD,vec3(0,1,0))),u=cross(r,FWD); vec3 d=normalize(FWD+e.x*r+e.y*u);
 float tg=d.y<0.?(GND-EYE.y)/d.y:1e5; vec3 bg=sky(d); float te=1e5;
 // blocks and ground inside the box by DDA
 vec3 inv=1./(d+vec3(equal(d,vec3(0)))*1e-6); vec3 a=(vec3(0)-EYE)*inv,b=(sz-EYE)*inv; vec3 lo=min(a,b),hi=max(a,b); float t0=max(max(lo.x,lo.y),max(lo.z,0.)),t1=min(hi.x,min(hi.y,hi.z));
 bool hit=false; vec3 nrm=vec3(0,1,0);
 if(t1>t0){vec3 p=(EYE+d*(t0+1e-3))/H; ivec3 c=ivec3(floor(p)); vec3 dl=abs(inv)*H; vec3 sd=sign(d); vec3 tm=(vec3(c)+max(sd,0.)-EYE/H)*inv*H; float t=t0; for(int i=0;i<600;i++){ if(!inside(c))break; if(f_(c).w<.5){hit=true;te=t;break;} int m=tm.x<tm.y?(tm.x<tm.z?0:2):(tm.y<tm.z?1:2); t=tm[m];tm[m]+=dl[m];c[m]+=int(sd[m]);nrm=vec3(0);nrm[m]=-sd[m];}}
 if(!hit&&tg<te){te=tg;hit=true;nrm=vec3(0,1,0);}
 if(hit&&te<9e4){vec3 p=EYE+d*te; vec3 lt=vec3(0,1,0); vec3 qn=(p+nrm*.3*H)/sz; if(all(greaterThan(qn,vec3(0)))&&all(lessThan(qn,vec3(1))))lt.xy=textureLod(L,qn,0).xy; vec3 g=p.y<GND+.02*H?vec3(.20,.29,.10):vec3(.42,.36,.30); g*=.8+.4*h31(floor(p*2.+.01)); if(p.y<GND-.3*H)g=vec3(.3,.22,.15)*(.8+.4*h31(floor(p*2.+.01)));
  bg=g*(SUNC*max(dot(nrm,SUN),0.)*exp(-lt.x)+sky(vec3(0,1,0))*lt.y*.9); float fg=1.-exp(-te/3000.); bg=mix(bg,sky(vec3(d.x,0,d.z)),fg);}
 float T=1.;vec3 C=vec3(0); t1=min(t1,te);
 float ct=dot(d,SUN); 
 if(t1>t0){float st=.6*H; float j=fract(52.9829189*fract(dot(vec2(q),vec2(.06711056,.00583715)))); float t=t0+st*j; 
  for(int i=0;i<700&&t<t1&&T>.01;i++,t+=st){vec3 p=EYE+d*t;vec4 s=textureLod(S,p/sz,0); float x=s.x+s.y+s.z; if(x<1e-4)continue;
   if(DETAIL>0){float n=vn(p/H/2.5)*.55+vn(p/H/1.2)*.3+vn(p/H*1.7)*.15; float k=smoothstep(.0,.35,x); x*=mix(smoothstep(.25,.75,n)*1.8,1.,k*.7);}
   vec4 l=textureLod(L,p/sz,0); vec3 al=mix(DUSTC,vec3(.16,.15,.145),s.x/(s.x+s.y+s.z+1e-6)); vec3 li=vec3(0); float A=1.,B=1.,G=.6; 
   for(int o=0;o<4;o++){float g=G; float ph=mix((1.-g*g)/pow(1.+g*g-2.*g*ct,1.5),(1.-.09)/pow(1.09+.6*ct,1.5),.4)*.25; li+=A*pow(al,vec3(o+1))*SUNC*ph*exp(-B*l.x); A*=.75;B*=.4;G*=.5;}
   vec3 ms=al/(1.6-.6*al); li=li*1.6+ms*sky(vec3(.3,.9,0))*l.y*.85+ms*vec3(.20,.27,.12)*SUNC*.12*exp(-p.y/20.);
   float a=1.-exp(-x*st); C+=T*a*li; T*=1.-a;}}
 vec3 o=C+bg*T; o=1.-exp(-o*1.25); imageStore(O,ivec2(q.x,q.y),vec4(pow(o,vec3(1./2.2)),1));}
