package ua.zentix.destruction.law;
import java.util.*;
final class Fold { static final Stuff K=Stuffs.BRICK,B=Stuffs.BOARDS,C=Stuffs.CONCRETE;
 static int[] count(Fz f){ Stand s=f.st(); int held=0,lost=0,wrong=0; for(int i=0;i<s.n;i++) if(s.stuff[i].plate()) for(int w:new int[]{0,4}){ int[] ds={w==0?4:0,w==0?5:1,2,3}; for(int d:ds){ int h=Break.holds(s.cells,s.x[i],s.y[i],s.z[i],d,w,new int[1]); if(h<=0) continue; held++; int dx=d==0?1:d==1?-1:0,dy=d==2?1:d==3?-1:0,dz=d==4?1:d==5?-1:0; int x=s.x[i]+h*dx,y=s.y[i]+h*dy,z=s.z[i]+h*dz; if(y<0) continue; if(!s.cells.at(x,y,z).plate()) lost++; else { int gap=0; for(int k=1;k<h;k++) if(!s.cells.at(s.x[i]+k*dx,s.y[i]+k*dy,s.z[i]+k*dz).plate()) gap++; if(gap>0) wrong++; } } } return new int[]{held,lost,wrong}; }
 public static void main(String[] a){ 
  Fz f=new Fz(); f.box(0,0,0,4,3,0,B).box(5,0,1,9,3,1,B); System.out.println("wall with a step: ways held, holder's cell is air, another block behind a gap "+Arrays.toString(count(f)));
  f=new Fz().walls(0,0,0,9,7,4,K).box(3,0,0,5,3,0,Stuff.AIR).box(3,0,-1,5,3,-1,K); System.out.println("house with a bay "+Arrays.toString(count(f)));
  int[] all=new int[3]; for(int q=0;q<400;q++){ Fz g=Fz.of(q); if(g.at.size()==0) continue; int[] c=count(g); for(int k=0;k<3;k++) all[k]+=c[k]; } System.out.println("400 random houses "+Arrays.toString(all));
  for(double kg:new double[]{.5,.7,1,2,4}) { int[] r=new int[4]; for(int bay=0;bay<2;bay++){ Town t=new Town().house(0,0,9,7,4,K,C); if(bay==1) t.box(3,0,0,5,3,0,Stuff.AIR).box(3,0,-1,5,3,-1,K).box(3,4,-1,5,4,-1,C); Two w=Two.of(t,Winds.at(t),new int[]{4,1,3},kg); r[2*bay]=w.off.lost(); r[2*bay+1]=w.on.lost(); } System.out.println("brick 9x7 "+kg+" kg: plain "+r[0]+">"+r[1]+", with a bay of 3 one forward "+r[2]+">"+r[3]); }
 } }
