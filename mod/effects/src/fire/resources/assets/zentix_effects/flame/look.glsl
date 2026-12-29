// What the rays of the picture do in two cells each way. 1: they read the gas. Less: they leap, for no gas is near, four cells being as far as it goes on between two steps (up to 17 m/s, for 1/30 s): 0 over the tile of eight, FOUR over four cells.
// Or gas is near, but the wind here leads no place of these cells to it, neither back to the step before nor on to the last one, and whatever they read would be nothing: HALF over four cells, TWO over these two.
// What is not marked was wiped before. X: the step before the last, which the picture is made of as well. dt: of a step.
layout(r8,binding=0) uniform writeonly image3D O;
shared uint near8, some8, was[16], is[16]; shared int low[3], high[3];
const float FOUR=.25, HALF=.5, TWO=.75;
const float SOME=5e-4;   // the mean of eight cells; the picture shows no gas under ten times as much (draw.fsh), and one cell of eight has at most eight times
void main(){
 ivec3 e; { uint a=tile[gl_WorkGroupID.x]; e=ivec3(a&1023u,a>>10&1023u,a>>20); } ivec3 l=ivec3(gl_LocalInvocationID); uint n=gl_LocalInvocationIndex;
 if(n==0u){ near8=some8=0u; } if(n<16u){ was[n]=0u; is[n]=0u; } if(n<3u){ low[n]=9999; high[n]=-9999; } barrier();
 // the gas by twos of cells, from four cells before the tile to four behind it: a bit each
 vec3 p=vec3(e*8-4+2*l+1)/vec3(N); uint bit=1u<<(n&31u); bool a=texture(X,p).r>SOME, b=texture(S,p).r>SOME;
 if(a) atomicOr(was[n>>5],bit); if(b) atomicOr(is[n>>5],bit);
 if(a||b){ uint to=0u; for(int k=0;k<8;k++){ ivec3 o=l-2*ivec3(k&1,k>>1&1,k>>2); if(all(greaterThanEqual(o,ivec3(0)))&&all(lessThan(o,ivec3(6)))) to|=1u<<k; } atomicOr(near8,to); }
 // the slowest and the fastest each way that a place in the tile has, in 1/64 m/s: of its cells and those round it
 ivec3 v0=ivec3(9999), v1=ivec3(-9999); for(uint i=n;i<1000u;i+=512u){ vec3 v=at(V,e*8-1+ivec3(i%10u,i/10u%10u,i/100u)).xyz*64.; v0=min(v0,ivec3(floor(v))); v1=max(v1,ivec3(ceil(v))); }
 for(int i=0;i<3;i++){ atomicMin(low[i],v0[i]); atomicMax(high[i],v1[i]); }
 barrier(); bool mine=n<64u&&near8!=0u; uint of=0u, met=0u; if(mine){
 // from where to where these two cells read: back by the speed for the step before, on by it for the last
 vec3 to=min(vec3(low[0],low[1],low[2]),0.)*dt/h/64., up=max(vec3(high[0],high[1],high[2]),0.)*dt/h/64.;
 l=ivec3(n&3u,n>>2&3u,n>>4); of=1u<<(l.x>>1|(l.y>>1)<<1|(l.z>>1)<<2); vec3 c=vec3(l*2+4); const float EDGE=.51;   // between eight cells
 ivec3 a0=clamp(ivec3(floor(c-up-EDGE))>>1,ivec3(0),ivec3(7)), a1=clamp(ivec3(floor(c+2.-to+EDGE))>>1,ivec3(0),ivec3(7)),
       b0=clamp(ivec3(floor(c+to-EDGE))>>1,ivec3(0),ivec3(7)), b1=clamp(ivec3(floor(c+2.+up+EDGE))>>1,ivec3(0),ivec3(7));
 uint row0=bitfieldInsert(0u,~0u,a0.x,a1.x-a0.x+1), row1=bitfieldInsert(0u,~0u,b0.x,b1.x-b0.x+1);
 for(int z=a0.z;z<=a1.z;z++) for(int y=a0.y;y<=a1.y;y++){ int r=y+8*z; met|=was[r>>2]>>(r&3)*8&row0; }
 for(int z=b0.z;z<=b1.z;z++) for(int y=b0.y;y<=b1.y;y++){ int r=y+8*z; met|=is[r>>2]>>(r&3)*8&row1; }
 if(met!=0u) atomicOr(some8,of); }
 barrier(); if(mine) imageStore(O,e*4+l,vec4((near8&of)==0u?FOUR:met!=0u?1.:(some8&of)==0u?HALF:TWO));
}
