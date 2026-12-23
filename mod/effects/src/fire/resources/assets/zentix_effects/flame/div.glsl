layout(rgba16f,binding=0) uniform writeonly image3D O; uniform float SWELL;
float w(ivec3 c,ivec3 d,int k){ return solid(c+d)>.5?0.:at(V,c+d)[k]; }
void main(){ ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,N))) return; if(solid(c)>.5){ imageStore(O,c,vec4(0)); return; }
 float d=.5*(w(c,D[0],0)-w(c,D[1],0)+w(c,D[2],1)-w(c,D[3],1)+w(c,D[4],2)-w(c,D[5],2))/h; vec4 s=at(S,c); d-=SWELL*s.r*s.g; 
 imageStore(O,c,vec4(at(V,c).w*.9,d,0,0)); }
