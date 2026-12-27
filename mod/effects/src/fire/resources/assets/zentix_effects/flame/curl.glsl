layout(rgba16f,binding=0) uniform writeonly image3D O;
void main(){ ivec3 c=cell(); if(any(greaterThanEqual(c,N))) return;
 vec3 a=at(V,c+D[0]).xyz-at(V,c+D[1]).xyz,b=at(V,c+D[2]).xyz-at(V,c+D[3]).xyz,d=at(V,c+D[4]).xyz-at(V,c+D[5]).xyz;
 vec3 k=vec3(b.z-d.y,d.x-a.z,a.y-b.x)/(2.*h); imageStore(O,c,vec4(k,length(k))); }
