#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=4) in;
uniform ivec3 M; uniform int OP; uniform int COL; uniform float OM;
layout(binding=0) uniform sampler3D P; layout(binding=1) uniform sampler3D FL; layout(binding=2) uniform sampler3D R; layout(binding=3) uniform sampler3D C;
layout(r32f,binding=0) uniform image3D O;
float g_=0.;
float p_(ivec3 c){return (any(lessThan(c,ivec3(0)))||any(greaterThanEqual(c,M)))?-g_:texelFetch(P,c,0).r;}
void main(){ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,M)))return;
 if(OP==3){ // restrict residual of fine (P,FL,R fine) to coarse
  ivec3 FM=textureSize(R,0); float s=0.; for(int i=0;i<8;i++){ivec3 q=c*2+ivec3(i&1,(i>>1)&1,i>>2); if(all(lessThan(q,FM)))s+=texelFetch(R,q,0).r;} imageStore(O,c,vec4(s*.5));return;} 
 vec3 a=texelFetch(FL,c,0).xyz; float bx=texelFetch(FL,c+ivec3(1,0,0),0).x,by=texelFetch(FL,c+ivec3(0,1,0),0).y,bz=texelFetch(FL,c+ivec3(0,0,1),0).z;
 float dg=a.x+a.y+a.z+bx+by+bz;
 if(OP==2){ // prolong-add: P fine, C coarse
   vec3 cs=vec3(textureSize(C,0)); imageStore(O,c,vec4(p_(c)+(dg>0.?textureLod(C,(vec3(c)+.5)*.5/cs,0).r:0.)));return;}
 g_=texelFetch(P,c,0).r; float s=a.x*p_(c-ivec3(1,0,0))+a.y*p_(c-ivec3(0,1,0))+a.z*p_(c-ivec3(0,0,1))+bx*p_(c+ivec3(1,0,0))+by*p_(c+ivec3(0,1,0))+bz*p_(c+ivec3(0,0,1));
 float r=texelFetch(R,c,0).r; float p=p_(c);
 if(OP==0){ if(((c.x+c.y+c.z)&1)==COL&&dg>1e-3)p=mix(p,(s-r)/dg,OM); if(dg<=1e-3)p=0.; imageStore(O,c,vec4(p));}
 else if(OP==1)imageStore(O,c,vec4(dg>1e-3?r-(s-dg*p):0.));}
