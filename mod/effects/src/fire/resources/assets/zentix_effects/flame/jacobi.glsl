// Jacobi, each step carried on by the one before (Chebyshev): five take as much of what is wide away as ten without, and that is what is left after the last step's pressure. What is written over is the pressure of two steps ago
layout(r16f,binding=0) uniform image3D O; uniform float on;
void main(){ ivec3 c=cell(); if(any(greaterThanEqual(c,N))) return; vec2 a=texelFetch(R,c,0).rg; int m=int(a.g); if((m&SELF)!=0){ imageStore(O,c,vec4(0)); return; }
 float s=0.; int n=6-bitCount(m&63);
 for(int i=0;i<6;i++){ if((m>>i&1)!=0) continue; ivec3 o=c+D[i]; if((m&EDGE)!=0&&(any(lessThan(o,ivec3(0)))||any(greaterThanEqual(o,N)))) continue; s+=texelFetch(X,o,0).r; }
 float p=n>0?(s-h*h*a.r)/float(n):0.; if(on!=1.){ float was=imageLoad(O,c).r; p=was+on*(p-was); } imageStore(O,c,vec4(p)); }
