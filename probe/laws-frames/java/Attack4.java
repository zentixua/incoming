package ua.zentix.destruction.law;
// A fresh reader's attack on the rule (docs/design/laws/laws-frames.md), kept as it came: run it after every change of Space or Grids.
import java.util.*;
final class Attack4 {
  public static void main(String[] x) throws Exception{
    Random r=new Random(2);
    // shut round hull: blocks joined only by edges; box hull with crate-craft touching; openings out of it?
    Town d=Attack1.sky();int n=0;for(int a=0;a<9;a++)for(int b=0;b<9;b++)for(int c=0;c<9;c++){int m=Math.abs(a-4)+Math.abs(b-4);if(m==4&&c<9||m<4&&(c==0||c==8))d.set(a,b,c,Attack1.W);}
    Town bx=Attack1.sky();bx.box(0,0,0,4,4,4,Attack1.W).box(1,1,1,3,3,3,Stuff.AIR);
    for(int k=0;k<2;k++){int leak=0;int N=100;for(int i=0;i<N;i++){int e=k==0?9:5;
      Stance p=new Stance(new double[]{e/2.,e/2.,e/2.},new double[]{r.nextDouble(),r.nextDouble(),r.nextDouble()}).turn(360*r.nextDouble(),r.nextGaussian(),r.nextGaussian(),r.nextGaussian());
      Land a=new Land("h",k==0?d:bx,new int[]{0,0,0,e-1,e-1,e-1},p,true),w=new Land("s",Attack1.sky(),new int[]{-9,-9,-9,9,9,9},Stance.still(),false);Space s;
      if(k==1){double[] q=new double[3];p.world(5+2.5,2.5+r.nextDouble(),2.5,q);Stance p2=new Stance(new double[]{2.5,2.5,2.5},q);System.arraycopy(p.r,0,p2.r,0,9);s=new Space(a,new Land("h2",bx,new int[]{0,0,0,4,4,4},p2,true),w);}else s=new Space(a,w);
      Grids g=new Grids(s,101325,Attack1.R,new double[3]);int in=Attack1.pc(g,p.at[0],p.at[1],p.at[2]);boolean l=Attack1.joined(g,in,Attack1.pc(g,8.9,8.9,8.9));for(int j=0;j<g.air.k;j++)if(g.crosses(j))l=true;if(l)leak++;}
      System.out.println((k==0?"round shut hull joined by edges":"two shut hulls side by side, touching")+": leaks in "+leak+" of "+N);}
    // two open-ended boxes of one size that overlap half a block: does the order of the list matter?
    for(int o=0;o<2;o++){Town t=Attack1.sky();t.box(0,0,0,4,4,4,Attack1.W).box(0,1,1,3,3,3,Stuff.AIR);Town t2=Attack1.sky();t2.box(0,0,0,4,4,4,Attack1.W).box(1,1,1,3,3,3,Stuff.AIR);
      Land a=new Land("open",t,new int[]{0,0,0,4,4,4},Stance.still(),true),b=new Land("shut",t2,new int[]{0,0,0,4,4,4},new Stance(new double[3],new double[]{-3,0,0}),true),w=new Land("s",Attack1.sky(),new int[]{-9,-9,-9,9,9,9},Stance.still(),false);
      Grids g=new Grids(o==0?new Space(a,b,w):new Space(b,a,w),101325,Attack1.R,new double[3]);
      System.out.println("one size, overlapping, order "+o+": sizes "+a.size()+" "+b.size()+" openings between "+g.between+" shut one's inside joined to the open one's "+Attack1.joined(g,Attack1.pc(g,-1.5,2.5,2.5),Attack1.pc(g,3.5,2.5,2.5)));}
    // F2's own table: readings that are next to nothing in both
    for(String s:new String[]{"in","beside"}){Gas2.Scene c=Gas2.pick(s,30,0);double[][] v=Gas2.two(c,1);int small=0,all=0;for(double[] m:v)for(int i=0;i<25;i++){double top=0;for(double[] q:v)for(int j=0;j<25;j++)if(Gas2.KIND[j].equals(Gas2.KIND[i]))top=Math.max(top,Math.abs(q[j]));all++;if(Math.abs(m[i])<.01*top)small++;}
      System.out.println(s+": readings under a hundredth of their kind's greatest: "+small+" of "+all);}
  }
}
