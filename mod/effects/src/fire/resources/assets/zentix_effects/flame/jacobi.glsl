layout(rgba16f,binding=0) uniform writeonly image3D O; uniform int red;
void main(){ ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,N))) return; vec2 a=texelFetch(X,c,0).rg; if(solid(c)>.5){ imageStore(O,c,vec4(0)); return; }
 float s=0.,n=0.; for(int i=0;i<6;i++){ ivec3 o=c+D[i]; if(solid(o)>.5) continue; n+=1.; if(any(lessThan(o,ivec3(0)))||any(greaterThanEqual(o,N))) continue; s+=texelFetch(X,o,0).r; }
 float p=n>0.?(s-h*h*a.g)/n:0.; imageStore(O,c,vec4(p,a.g,0,0)); }
