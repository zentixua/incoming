// divergence, the first guess of the pressure, and what stands round a cell: the steps of the pressure ask no block again
layout(rg16f,binding=0) uniform writeonly image3D O; layout(r16f,binding=1) uniform writeonly image3D P; uniform float SWELL;
void main(){ ivec3 c=cell(); if(any(greaterThanEqual(c,N))) return; int m=0; for(int i=0;i<6;i++) if(solid(c+D[i])>.5) m|=1<<i;
 if(solid(c)>.5){ imageStore(O,c,vec4(0,m|SELF,0,0)); imageStore(P,c,vec4(0)); return; }
 float u[6]; for(int i=0;i<6;i++) u[i]=(m>>i&1)!=0?0.:at(V,c+D[i])[i>>1];
 float d=.5*(u[0]-u[1]+u[2]-u[3]+u[4]-u[5])/h; vec2 s=at(S,c).rg; d-=SWELL*s.r*s.g;
 if(any(equal(c,ivec3(0)))||any(equal(c,N-1))) m|=EDGE;
 imageStore(O,c,vec4(d,m,0,0)); imageStore(P,c,vec4(at(V,c).w*.9)); }
