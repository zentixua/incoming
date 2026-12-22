#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=4) in;
layout(binding=1) uniform sampler3D FL; layout(rgba16f,binding=0) uniform writeonly image3D O;
void main(){ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,imageSize(O))))return; ivec3 q=c*2; vec4 r=vec4(0);
 for(int i=0;i<4;i++){int a=i&1,b=i>>1; r.x+=texelFetch(FL,q+ivec3(0,a,b),0).x;r.y+=texelFetch(FL,q+ivec3(a,0,b),0).y;r.z+=texelFetch(FL,q+ivec3(a,b,0),0).z;} imageStore(O,c,r*.25);}
