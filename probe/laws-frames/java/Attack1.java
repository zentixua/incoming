package ua.zentix.destruction.law;
// A fresh reader's attack on the rule (docs/design/laws/laws-frames.md), kept as it came: run it after every change of Space or Grids.
import java.util.*;
final class Attack1 {
  static final double R=101325/(287*288.15);
  static final Stuff W=Stuffs.BOARDS,C=Stuffs.CONCRETE,O=Stuff.AIR;
  static Town sky(){Town t=new Town();t.ground=O;return t;}
  static double[] room(Grids g, Land l, int x0,int x1){ // mass, energy(+), mean over
    int k=Arrays.asList(g.s.of).indexOf(l),b=g.s.base[k]; double m=0,e=0,v=0;
    for(int c=0;c<l.holds.length;c++){int p=g.piece[b+c]; if(p<0||l.x(c)<x0||l.x(c)>x1)continue; double f=g.free[b+c]/g.air.room[p]; m+=f*g.air.mass[p]; e+=f*g.air.energy[p]; v+=g.free[b+c];}
    return new double[]{m,e,v,.4*e/v-101325};}
  static boolean joined(Grids g,int p,int q){int n=g.air.n;int[] f=new int[n+1];for(int i=0;i<=n;i++)f[i]=i;
    for(int l=0;l<g.air.k;l++){int a=g.air.a[l],b=g.air.b[l];if(a<0||b<0||g.air.area[l]<=0)continue;a=r(f,a);b=r(f,b);f[a]=b;}return r(f,p)==r(f,q);}
  static int r(int[] f,int i){while(f[i]!=i)i=f[i]=f[f[i]];return i;}
  static int pc(Grids g,double x,double y,double z){int c=g.s.whose(x,y,z,new double[3]);return c<0?-1:g.piece[c];}
  static void sums(String n,Grids g,double kg0,double j0){System.out.printf(Locale.ROOT,"   %s: kg missing (booked) %.3e of %.1f, J missing %.3e; named lost %.3g J, newMass %.3g outMass %.3g%n",n,g.air.total(g.air.mass)+g.air.outMass-g.air.newMass-kg0,kg0,g.air.total(g.air.energy)+g.air.total(g.air.motion)+g.air.outEnergy+g.air.work-g.air.newEnergy-j0,g.lost,g.air.newMass,g.air.outMass);}
  static void piston(boolean two){
    // shut tunnel 24x5x5 in concrete; a shut hull 5x5x5 fills it; 3 bar over on its +x side; hull goes +x at 5 m/s
    for(double v:new double[]{0,2,5}){
    Town t=new Town();t.box(-1,-1,-1,24,5,5,C).box(0,0,0,23,4,4,O);
    Town h=sky();h.box(0,0,0,4,4,4,W).box(1,1,1,3,3,3,O);
    Stance p=new Stance(new double[3],new double[]{6.03,0,0}).moves(v,0,0);
    Land w=new Land("w",t,new int[]{-1,-1,-1,24,5,5},Stance.still(),false),a=new Land("h",h,new int[]{0,0,0,4,4,4},p,true);
    Grids g=new Grids(new Space(w,a),101325,R,new double[3]);
    int b=g.s.base[1];Set<Integer> hot=new HashSet<>();
    for(int c=0;c<w.holds.length;c++)if(w.x(c)>=11&&g.piece[b+c]>=0)hot.add(g.piece[b+c]);
    for(int i:hot){g.air.energy[i]*=4;g.air.smoke[i]=g.air.mass[i];}
    double kg0=g.air.total(g.air.mass),j0=g.air.total(g.air.energy);
    System.out.printf("piston v=%.0f joined? %b%n",v,joined(g,pc(g,2,2,2),pc(g,20,2,2)));
    double x=6.03;
    for(int i=0;i<20;i++){ if(i>0)g.after();g.make(.05);for(int k=0;k<10;k++)g.air.on(.005,.05-.005*k);x+=v*.05;
      if(i%5==4){double sm=0;double[] q=room(g,w,0,(int)x-1),q2=room(g,w,(int)x+6,23);for(int c=0;c<w.holds.length;c++)if(g.piece[b+c]>=0&&w.x(c)<x)sm+=g.air.smoke[g.piece[b+c]]*g.free[b+c]/g.air.room[g.piece[b+c]];
      System.out.printf(Locale.ROOT,"  t=%.2f behind: %.0f Pa over, smoke %.2f kg; before: %.0f Pa over%n",(i+1)*.05,q[3],sm,q2[3]);}}
    sums("piston",g,kg0,j0);}
  }
  static void rooms(){
    // two shut rooms, a wall of 3 m between; a crate goes in each; the left at 4 bar
    for(boolean second:new boolean[]{false,true}){
    Town t=new Town();t.box(-1,-1,-1,23,8,8,C).box(0,0,0,9,7,7,O).box(13,0,0,22,7,7,O);
    Town c1=sky();c1.box(0,0,0,2,2,2,W);
    Land w=new Land("w",t,new int[]{-1,-1,-1,23,8,8},Stance.still(),false);
    Land a=new Land("a",c1,new int[]{0,0,0,2,2,2},new Stance(new double[3],new double[]{1.1,2.1,2.1}).moves(4,0,0),true),
         d=new Land("b",c1,new int[]{0,0,0,2,2,2},new Stance(new double[3],new double[]{14.1,2.1,2.1}).moves(second?4:0,0,0),true);
    Grids g=new Grids(new Space(w,a,d),101325,R,new double[3]);
    int b=g.s.base[2];Set<Integer> hot=new HashSet<>();
    for(int c=0;c<w.holds.length;c++)if(w.x(c)<=9&&g.piece[b+c]>=0)hot.add(g.piece[b+c]);
    for(int i:hot)g.air.energy[i]*=4;
    double kg0=g.air.total(g.air.mass),j0=g.air.total(g.air.energy);
    for(int i=0;i<20;i++){if(i>0)g.after();g.make(.05);for(int k=0;k<10;k++)g.air.on(.005,.05-.005*k);}
    System.out.printf(Locale.ROOT,"two shut rooms, crate in the right one %s: after 1 s left %.0f Pa over, right %.0f Pa over%n",second?"moves":"rests",room(g,w,0,9)[3],room(g,w,13,22)[3]);
    sums("rooms",g,kg0,j0);}
  }
  static void enters(double hot){
    // a hull comes out of the rock (or from past the worked box) into a shut room
    for(int mode=0;mode<2;mode++){
    Town t=new Town();t.box(-1,-1,-1,16,8,8,C).box(0,0,0,15,7,7,O);if(mode==1)t.box(-1,1,1,-1,6,6,O);
    Town c1=sky();c1.box(0,0,0,4,2,2,W);
    Land w=new Land("w",t,new int[]{-1,-1,-1,16,8,8},Stance.still(),false),a=new Land("a",c1,new int[]{0,0,0,4,2,2},new Stance(new double[3],new double[]{-4.9,2.1,2.1}).moves(4,0,0),true);
    Grids g=new Grids(new Space(w,a),101325,R,new double[3]);
    for(int i=0;i<g.air.n;i++)g.air.mass[i]/=hot;
    double kg0=g.air.total(g.air.mass),j0=g.air.total(g.air.energy);
    boolean nan=false;int at=-1;double min=1e9;
    for(int i=0;i<20;i++){if(i>0)g.after();g.make(.05);for(double m:g.air.mass)min=Math.min(min,m);if(min<=0&&at<0){at=i;break;}for(int k=0;k<10;k++)g.air.on(.005,.05-.005*k);}
    System.out.printf(Locale.ROOT,"enters %s, air %.0f times thinner: room %.0f Pa over, least mass of a piece %.3g (tick %d)%n",mode==0?"out of rock":"by an opening from past the box",hot,room(g,w,0,15)[3],min,at);
    sums("enters",g,kg0,j0);}
  }
  public static void main(String[] x){piston(false);rooms();enters(1);enters(6);}
}
