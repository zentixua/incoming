package ua.zentix.destruction.law;
import java.util.*;
final class Rest { public static void main(String[] a){ Timed.levels=true; Solid.strength=1;
 Town t=Trial.storeys(0); List<int[]> at=Trial.blocks(t);
 for(double g:new double[]{0,.05,.1,.15}){ 
  Timed d=new Timed(t,at,1/60.0,1e-4); Solid s=new Solid(t,at,1);
  for(int j=0;j<3;j++) System.arraycopy(d.s.proven[j],0,s.proven[j],0,s.faces);
  System.arraycopy(d.s.q,0,s.q,0,s.q.length); s.weigh(g,0); s.solve(1e-5); double w=s.worst(); double f=-1;
  for(int n=0;n<240;n++){ d.push=9.81*g*Math.sin(2*Math.PI*2*n*d.dt); d.step(1e-4); if(f<0&&!d.fell.isEmpty()) f=n*d.dt; }
  System.out.printf("%.2f g: at rest worst joint %.2f of its strength; in time %d fell, first %.1f s%n",g,w,d.fell.size(),f);
 }}}
