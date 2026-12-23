layout(rgba16f,binding=0) uniform writeonly image3D O;
void main(){ ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,N))) return; vec4 a=texelFetch(S,c,0); if(solid(c)>.5){ vec4 s=vec4(0); float n=0.; for(int i=0;i<6;i++) if(solid(c+D[i])<.5){ s+=at(S,c+D[i]); n+=1.; } a=n>0.?s/n:vec4(0); } imageStore(O,c,a); }
