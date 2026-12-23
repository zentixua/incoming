layout(rgba16f,binding=0) uniform writeonly image3D OV; layout(rgba16f,binding=1) uniform writeonly image3D OS;
uniform float LIFE, COOL, LIFT, SWIRL, GUSH; uniform vec3 wind;
vec3 curl(ivec3 c){ return texelFetch(X,clamp(c,ivec3(0),N-1),0).xyz; }
void main(){
  ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,N))) return;
  if(solid(c)>.5){ imageStore(OV,c,vec4(0)); imageStore(OS,c,vec4(0)); return; }
  vec3 p=vec3(c)+.5, v=at(V,c).xyz, mid=p-.5*dt/h*v; vec3 vm=texture(V,mid/N).xyz; vec3 q=p-dt/h*vm;
  vec4 nv=texture(V,q/N), ns=texture(S,q/N);
  // sharper: MacCormack on what is seen, held between the corners it came from
  vec3 f=p+dt/h*vm; vec4 back=texture(S,(q+dt/h*texture(V,q/N).xyz)/N), here=at(S,c); vec4 mc=ns+.5*(here-back);
  ivec3 b=ivec3(floor(q-.5)); vec4 lo=vec4(1e9), hi=vec4(-1e9); for(int i=0;i<8;i++){ vec4 a=at(S,b+ivec3(i&1,i>>1&1,i>>2)); lo=min(lo,a); hi=max(hi,a);} ns=clamp(mc,lo,hi);
  // burning faces beside it
  float give=0.; vec3 away=vec3(0); for(int i=0;i<6;i++){ ivec3 o=c+D[i]; if(o.y<0||any(lessThan(o,ivec3(0)))||any(greaterThanEqual(o,N))) continue; vec2 w=texelFetch(B,o,0).rg; if(w.r>.5&&w.g>0.){ give=max(give,w.g*(i==2?.35:1.)); away-=vec3(D[i]); } }
  give=max(give,texelFetch(B,c,0).g); float burnt=1.; float r=ns.r, T=ns.g, soot=ns.b;
  float was=r; r=max(0.,r-dt/LIFE*(1.+.5*T)); soot+= (was>0.&&r<=.0||was>.3&&r<=.3)?.35*was+.12:0.;
  if(give>0.){ vec3 w=vec3(c)*h+org; float a=texture(NO,w/5.+vec3(0,-t*.05,t*.03)).r*.65+texture(NO,w/1.7+vec3(t*.21,-t*.35,0)).r*.35; float puff=.5+.5*sin(6.2832*(t*2.1+3.*texture(NO,w/4.).r)); a=a*.8+.2*puff; float on=smoothstep(.76-.38*give,.84-.38*give,a); r=max(r,on*(.75+.25*give)); T=max(T,on); nv.xyz+=away*on*GUSH*dt; }
  T*=exp(-dt*COOL*(r>0.?.25:1.)); soot*=exp(-dt*.5);
  vec3 cu=curl(c); float l=length(cu); vec3 g=vec3(length(curl(c+D[0]))-length(curl(c+D[1])),length(curl(c+D[2]))-length(curl(c+D[3])),length(curl(c+D[4]))-length(curl(c+D[5])));
  vec3 n=g/(length(g)+1e-3); nv.xyz+=dt*SWIRL*h*cross(n,cu);
  nv.y+=dt*LIFT*T; float edge=min(min(min(float(c.x),float(N.x-1-c.x)),min(float(c.z),float(N.z-1-c.z))),float(N.y-1-c.y)); if(edge<4.) nv.xyz=mix(wind,nv.xyz,.9);
  nv.xyz=mix(nv.xyz,wind,1.-exp(-dt*.25)); nv.xyz=clamp(nv.xyz,-14.,14.);
  imageStore(OV,c,vec4(nv.xyz,at(V,c).w)); imageStore(OS,c,vec4(r,T,min(soot,2.),0));
}
