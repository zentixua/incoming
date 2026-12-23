layout(rgba16f,binding=0) uniform writeonly image3D O;
float pr(ivec3 c,float me){ if(solid(c)>.5) return me; if(any(lessThan(c,ivec3(0)))||any(greaterThanEqual(c,N))) return 0.; return texelFetch(X,c,0).r; }
void main(){ ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,N))) return; if(solid(c)>.5){ imageStore(O,c,vec4(0)); return; }
 float me=texelFetch(X,c,0).r; vec3 g=vec3(pr(c+D[0],me)-pr(c+D[1],me),pr(c+D[2],me)-pr(c+D[3],me),pr(c+D[4],me)-pr(c+D[5],me))/(2.*h); vec3 v=at(V,c).xyz-g;
 for(int i=0;i<6;i++) if(solid(c+D[i])>.5){ float into=dot(v,vec3(D[i])); if(into>0.) v-=into*vec3(D[i]); }
 imageStore(O,c,vec4(v,me)); }
