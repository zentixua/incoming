layout(rgba16f,binding=0) uniform writeonly image3D O; layout(rg16f,binding=1) uniform writeonly image3D OS;
void main(){ ivec3 c=cell(); if(any(greaterThanEqual(c,N))) return; int m=int(texelFetch(R,c,0).g);
 if((m&SELF)!=0){ imageStore(O,c,vec4(0));
  // a block has the heat of the air at it, or the picture would fade towards it; it reads air only and writes blocks only, so in place
  int n=6-bitCount(m&63); if(n>0){ vec2 s=vec2(0); for(int i=0;i<6;i++) if((m>>i&1)==0) s+=at(S,c+D[i]).rg; imageStore(OS,c,vec4(s/float(n),0,0)); } return; }
 float me=texelFetch(X,c,0).r, p[6]; for(int i=0;i<6;i++){ ivec3 o=c+D[i]; p[i]=(m>>i&1)!=0?me:(m&EDGE)!=0&&(any(lessThan(o,ivec3(0)))||any(greaterThanEqual(o,N)))?0.:texelFetch(X,o,0).r; }
 vec3 v=at(V,c).xyz-vec3(p[0]-p[1],p[2]-p[3],p[4]-p[5])/(2.*h);
 for(int i=0;i<6;i++) if((m>>i&1)!=0){ float into=dot(v,vec3(D[i])); if(into>0.) v-=into*vec3(D[i]); }
 // no faster than the map of what is seen reckons with (look.glsl)
 imageStore(O,c,vec4(clamp(v,-16.,16.),me)); }
