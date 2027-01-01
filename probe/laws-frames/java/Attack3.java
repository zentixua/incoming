package ua.zentix.destruction.law;
// A fresh reader's attack on the rule (docs/design/laws/laws-frames.md), kept as it came: run it after every change of Space or Grids.
import java.util.*;
final class Attack3 {
  static final double R=Attack1.R; static final Stuff W=Attack1.W,C=Attack1.C,O=Stuff.AIR;
  static void price(){
    Town sky=Attack1.sky();
    for(int q:new int[]{4}){
      Land a0=new Land("ship",Price.ship(),new int[]{0,0,0,12,7,7},Stance.still(),true);Price p=new Price(a0,q);
      long tp=0,tg=0,tpr=0;int n=0;double off=0;int diff=0;
      for(int i=0;i<160;i++){
        Stance at=new Stance(new double[]{6.5,4,4},new double[]{i*.037%1,i*.11%1,-(i*.23%1)}).turn(i*7.3,.2,1,.4).moves(5,0,0);
        for(int k=0;k<20;k++)p.tick(at);long t=System.nanoTime();p.tick(at);t=System.nanoTime()-t;
        Land a=new Land("ship",Price.ship(),new int[]{0,0,0,12,7,7},at,true),w=new Land("sky",sky,new int[]{-10,-10,-10,9,9,9},Stance.still(),false);
        Grids g=new Grids(new Space(w,a),101325,R,new double[3]);g.make(.05);g.after();g.make(1e-9);
        int[] who=new int[64];double[] sh=new double[64];long z=System.nanoTime();
        for(int c=0;c<a.holds.length;c++)if(a.wall(c))for(int d=0;d<6;d++)g.pressing(0,c,d,4,who,sh);z=System.nanoTime()-z;
        if(i>=60){tp+=t;tg+=g.ns;tpr+=z;n++;}
        if(i==159)System.out.printf("Price: cut %d, openings %d, looks %d; Grids: openings between %d, all %d, looks %d, pieces %d%n",p.blocks,p.openings,p.looks,g.between,g.links,g.looks,g.air.n);
      }
      // the sky alone, so the hull's own part can be told
      long ts=0;for(int i=0;i<60;i++){Land w=new Land("sky",sky,new int[]{-10,-10,-10,9,9,9},Stance.still(),false);Grids g=new Grids(new Space(w),101325,R,new double[3]);g.make(.05);g.after();g.make(.05);if(i>=20)ts+=g.ns;}
      System.out.printf(Locale.ROOT,"looks %d: Price %.3f ms; Grids.make the same hull in a box of 20^3 %.2f ms (the empty box %.2f ms); pressing on its faces %.2f ms%n",q,tp/1e6/n,tg/1e6/n,ts/1e6/40,tpr/1e6/n);
    }
  }
  static Land beam(int n,Stuff s,double tilt){Town t=Attack1.sky();t.box(0,0,0,0,0,0,Stuffs.METAL).box(1,0,0,n,0,0,s);return new Land("b",t,new int[]{0,0,0,n,0,0},new Stance(new double[3],new double[3]).turn(tilt,0,0,1),true);}
  static void hull(){
    // proof taken level, then the craft banks, nothing lost
    for(double bank:new double[]{0,15,30,60,90,180}){
      StringBuilder b=new StringBuilder();
      for(int kind=0;kind<3;kind++){
        Land a;Map<Integer,Double> l=new HashMap<>();
        if(kind==0){Town t=Attack1.sky();t.box(0,0,0,20,0,2,W);a=new Land("deck",t,new int[]{0,0,0,20,0,2},new Stance(new double[3],new double[3]),true);l.put(a.cell(10,0,1),3000.);}
        else if(kind==1){a=new Land("ship",Price.ship(),new int[]{0,0,0,12,7,7},new Stance(new double[3],new double[3]),true);l.put(a.cell(6,7,3),3000.);}
        else {Town t=Attack1.sky();t.box(0,0,0,0,9,0,Stuffs.BRICK).box(1,0,0,8,0,0,Stuffs.BRICK);a=new Land("L",t,new int[]{0,0,0,8,9,0},new Stance(new double[3],new double[3]),true);l.put(a.cell(0,9,0),3000.);}
        Hull h=new Hull(a,l);a.pose=new Stance(new double[3],new double[3]).turn(bank,0,0,1);h.after(new boolean[a.holds.length]);
        b.append(String.format("  %s: %d parts, %d blocks let go",a.name,h.parts,h.torn));
      }
      System.out.printf("nothing lost, proof level, then banked %3.0f:%s%n",bank,b);
    }
    // no lift told: a deck of 41 hanging by one block between two halves, cut to a thread
    for(boolean lift:new boolean[]{true,false}){Town t=Attack1.sky();t.box(0,0,0,8,4,4,Stuffs.METAL).box(12,0,0,20,4,4,Stuffs.METAL).box(9,0,0,11,4,4,Stuffs.METAL);t.set(10,2,2,Stuffs.GLASS);
      Land a=new Land("two",t,new int[]{0,0,0,20,4,4},new Stance(new double[3],new double[3]),true);Map<Integer,Double> l=new HashMap<>();if(lift)for(int x=0;x<9;x++)for(int z=0;z<5;z++)l.put(a.cell(x,4,z),4000.);
      Hull h=new Hull(a,l);boolean[] g=new boolean[a.holds.length];for(int y=0;y<5;y++)for(int z=0;z<5;z++)if(y!=2||z!=2)g[a.cell(10,y,z)]=true;h.after(g);
      System.out.printf("two metal halves of 225 blocks left on one pane of glass, %s: %d parts, %d let go%n",lift?"lift on one half":"no lift told",h.parts,h.torn);}
    // and the lift jumps of the part by the tilt near 45
    for(double tl:new double[]{0,20,40,44,46,50,70,90}){Town t=Attack1.sky();t.box(0,0,0,1,9,0,W).box(0,0,0,12,1,0,W);Land a=new Land("L",t,new int[]{0,0,0,12,9,0},new Stance(new double[3],new double[3]).turn(tl,0,0,1),true);Map<Integer,Double> l=new HashMap<>();l.put(a.cell(0,9,0),1000.);l.put(a.cell(1,9,0),1000.);Hull h=new Hull(a,l);boolean[] g=new boolean[a.holds.length];g[a.cell(4,1,0)]=g[a.cell(5,1,0)]=true;h.after(g);System.out.printf("  tilt %.0f: %d let go",tl,h.torn);}
    System.out.println();
  }
  static void quiet(){
    // hull shut, moving and spinning in still air, and one in a small shut room
    for(int k=0;k<2;k++){Town c=Attack1.sky();c.box(0,0,0,6,4,4,W).box(1,1,1,5,3,3,O);Town cr=Attack1.sky();cr.box(0,0,0,0,0,0,W);
      Town t=new Town();t.box(-9,-9,-9,9,9,9,C).box(-8,-8,-8,8,8,8,O);
      Stance p=new Stance(new double[]{3.5,2.5,2.5},new double[]{.3,.2,.1}).turn(20,1,2,3);p.spin[0]=1;p.spin[1]=2;if(k==1)p.moves(8,0,0);
      Land w=new Land("w",t,new int[]{-9,-9,-9,9,9,9},Stance.still(),false),a=new Land("h",c,new int[]{0,0,0,6,4,4},p,true);
      Grids g=new Grids(new Space(w,a),101325,R,new double[3]);double kg=g.air.total(g.air.mass),j=g.air.total(g.air.energy);double worst=0,in=0,um=0;
      for(int i=0;i<(k==1?6:40);i++){if(i>0)g.after();g.make(.05);for(int q=0;q<10;q++){g.air.on(.005,.05-.005*q);for(int l=0;l<g.air.n;l++)worst=Math.max(worst,Math.abs(g.air.over(l)));for(double u:g.air.u)um=Math.max(um,Math.abs(u));}in=Math.max(in,Math.abs(g.over(g.s.at[0].at[0],g.s.at[0].at[1],g.s.at[0].at[2])));}
      System.out.printf(Locale.ROOT,"shut hull %s in a shut still room: most anywhere %.1f Pa, %.2f m/s; in its middle %.2g Pa%n",k==0?"spins":"spins and goes",worst,um,in);Attack1.sums("quiet",g,kg,j);}
  }
  static void inship(){
    // a shut ship flies (sky); inside it at 2 bar over a crate craft slides
    for(boolean slide:new boolean[]{false,true}){
    Town c=Attack1.sky();c.box(0,0,0,12,6,6,W).box(1,1,1,11,5,5,O);Town cr=Attack1.sky();cr.box(0,0,0,1,1,1,W);
    Stance p=new Stance(new double[3],new double[]{-12.03,0.1,0.2}).moves(8,0,0);
    Land s=new Land("ship",c,new int[]{0,0,0,12,6,6},p,true),d=new Land("crate",cr,new int[]{0,0,0,1,1,1},new Stance(new double[3],new double[]{-10.03+.4,1.3,1.4}).moves(slide?11:8,0,0),true),w=new Land("sky",Attack1.sky(),new int[]{-16,-5,-5,16,12,12},Stance.still(),false);
    Grids g=new Grids(new Space(s,d,w),101325,R,new double[3]);int b=g.s.base[1];
    Set<Integer> in=new HashSet<>();for(int i=0;i<s.holds.length;i++)if(!s.wall(i)&&g.piece[b+i]>=0)in.add(g.piece[b+i]);for(int i:in)g.air.energy[i]*=3;
    double kg=g.air.total(g.air.mass),j=g.air.total(g.air.energy);
    for(int i=0;i<30;i++){if(i>0)g.after();g.make(.05);for(int q=0;q<10;q++)g.air.on(.005,.05-.005*q);}
    System.out.printf(Locale.ROOT,"shut ship at 8 m/s with 202650 Pa over inside, a crate in it %s: after 1.5 s %.0f Pa%n",slide?"slides at 3 m/s":"rests",Attack1.room(g,s,1,11)[3]);Attack1.sums("ship",g,kg,j);}
  }
  static void minus(){
    // leaves the rock sideways in thin hot air: covers more than it bares
    Random r=new Random(1);int bad=0;String first="";int N=60;
    for(int i=0;i<N;i++){Town t=new Town();t.box(-1,-1,-1,12,10,10,C).box(0,0,0,11,9,9,O);Town c=Attack1.sky();c.box(0,0,0,4,2,2,W);
      double hot=2+8*r.nextDouble(),vx=4+6*r.nextDouble(),vy=3*r.nextDouble();
      Land w=new Land("w",t,new int[]{-1,-1,-1,12,10,10},Stance.still(),false),a=new Land("a",c,new int[]{0,0,0,4,2,2},new Stance(new double[3],new double[]{-3,2.1,2.1}).moves(vx,vy,0),true);
      Grids g=new Grids(new Space(w,a),101325,R,new double[3]);for(int k=0;k<g.air.n;k++)g.air.mass[k]/=hot;
      for(int k=0;k<15;k++){if(k>0)g.after();g.make(.05);double m=1e9,e=1e9;for(double q:g.air.mass)m=Math.min(m,q);for(double q:g.air.energy)e=Math.min(e,q);if(!(m>0&&e>0)){if(bad++==0)first=String.format(Locale.ROOT,"air %.1f times thinner, %.1f and %.1f m/s, tick %d: least mass %.3g kg, least energy %.3g J",hot,vx,vy,k,m,e);break;}for(int q=0;q<10;q++)g.air.on(.005,.05-.005*q);}}
    System.out.printf("hull out of a wall, on the slant, in hot air: mass under nothing in %d of %d; first: %s%n",bad,N,first);
  }
  static void meter(){
    // the push that f2 reads against the push the law feels, same state
    for(String n:new String[]{"in","beside"}){Gas2.Scene s=Gas2.pick(n,30,0);Grids g=new Grids(s.space(),101325,101325/(287*288.15),s.charge());g.give(s.charge()[0],s.charge()[1],s.charge()[2],Gas2.HEAT,1);
      Gas2.Meter m=new Gas2.Meter(s,1e-3);double[] f=new double[3];double now=0;int l=0;Land h=s.craft();int[] who=new int[64];double[] sh=new double[64];
      while(now<.1){double k=Math.min(Blown.step(now,1),.1-now);if(now<.09)g.air.burn(Gas2.AFTER*Math.min(k,.09-now)/.09);m.add(g::over,k);
        for(int c=0;c<h.holds.length;c++)if(h.wall(c))for(int d=0;d<6;d++){int e=h.cell(h.x(c)+Grids.D[d][0],h.y(c)+Grids.D[d][1],h.z(c)+Grids.D[d][2]);if(e>=0&&h.wall(e))continue;int q=g.pressing(l,c,d,4,who,sh);for(int i=0;i<q;i++)f[d/2]-=(d%2==0?1:-1)*sh[i]*g.air.over(who[i])*k;}
        g.air.on(k,1);now+=k;if(k<=0)break;}
      System.out.printf(Locale.ROOT,"%s, 30 deg, 100 ms, push on the hull: as F2 reads it %.0f %.0f %.0f N s, as the walls feel it (pressing) %.0f %.0f %.0f%n",n,m.net[0],m.net[1],m.net[2],f[0],f[1],f[2]);}
  }
  public static void main(String[] x){if(x.length>0){quiet();inship();minus();return;}hull();quiet();inship();minus();meter();price();}
}
