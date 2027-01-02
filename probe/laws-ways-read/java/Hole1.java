package ua.zentix.destruction.law;
import java.util.*;
final class Hole1 { 
 static Set<Long> far(List<Blown.Gone> l,int z){ Set<Long> s=new HashSet<>(); for(var g:l) if(g.z()>=z) s.add(Town.key(g.x(),g.y(),g.z())); return s; }
 public static void main(String[] a){ for(String how:new String[]{"charge in the outer wall","charge on the step before the wall"}) for(int away:new int[]{8,12,16}) for(double kg:new double[]{1,4}){ Map<Long,Stuff> of=new HashMap<>();
  for(int x=-3;x<=3;x++)for(int z=-6;z<=0;z++)for(int y=0;y<=3;y++) if(y==3||Math.abs(x)==3||z==-6||z==0) of.put(Turned.key(x,y,z),Stuffs.BRICK);
  for(int side=0;side<2;side++)for(int x=0;x<=5;x++)for(int z=0;z<8;z++)for(int y=0;y<=3;y++) if(y==3||x==0||x==5||z==0||z==7) of.put(Turned.key(side==0?-1-x:2+x,y,away+z),Stuffs.BRICK);
  int[] c={0,1,how.contains("step")?1:0}; Town t=new Town(); List<int[]> at=new ArrayList<>(); of.forEach((q,s)->{int[] p=Turned.at(q); t.set(p[0],p[1],p[2],s); at.add(p);});
  Blown b=new Blown(t,Blown.stand(t,at),c,kg,0); double top=0; String w=""; for(int o=0;o<b.peak.length;o++){ int i=o/6; if(b.s.z[i]>=away&&b.peak[o]>top){top=b.peak[o]; w=b.s.x[i]+","+b.s.y[i]+","+b.s.z[i]+" side "+o%6;} }
  var l=Blown.burst(t,at,c[0],c[1],c[2],kg); System.out.printf(Locale.ROOT,"%s, %.0f kg, alley of two %d off: greatest peak there %.0f kPa at %s; lost %d, of the houses across %d%n",how,kg,away,top/1e3,w,l.size(),far(l,away).size()); } } }
