#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=4) in;
#include common
layout(rgba16f,binding=0) uniform writeonly image3D O; uniform vec3 SUN;
float od(vec3 p,vec3 d,int n,float st,float gr){float t=st*.5,s=st,o=0.;vec3 sz=vec3(N)*H;for(int i=0;i<n;i++){vec3 q=(p+d*t)/sz;if(any(lessThan(q,vec3(0)))||any(greaterThan(q,vec3(1))))break; vec4 v=textureLod(S,q,0);o+=(v.x+v.y+v.z)*s; if(texelFetch(F,ivec3(q*vec3(N)),0).w<.5)return 50.; t+=s;s*=gr;}return o;}
void main(){ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,imageSize(O))))return; vec3 p=(vec3(c)+.5)*2.*H;
 float sun=od(p,SUN,40,H*1.2,1.05); float k=0.; 
 vec3 D[5]=vec3[5](vec3(0,1,0),vec3(.8,.6,0),vec3(-.8,.6,0),vec3(0,.6,.8),vec3(0,.6,-.8)); for(int i=0;i<5;i++)k+=exp(-.45*od(p,D[i],10,H*2.,1.4))*(i==0?.28:.18);
 imageStore(O,c,vec4(sun,k,0,0));}
