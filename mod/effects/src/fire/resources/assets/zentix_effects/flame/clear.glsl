// still air in tiles that fire has left
layout(rgba16f,binding=0) uniform writeonly image3D O; layout(rgba16f,binding=1) uniform writeonly image3D O1;
uniform vec3 wind;
void main(){ ivec3 c=cell(); if(any(greaterThanEqual(c,N))) return; imageStore(O,c,vec4(wind,0)); imageStore(O1,c,vec4(0)); }
