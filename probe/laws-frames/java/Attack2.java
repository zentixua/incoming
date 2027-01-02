package ua.zentix.destruction.law;
// A fresh reader's attack on the rule (docs/design/laws/laws-frames.md), kept as it came: run it after every change of Space or Grids.
import java.util.*;
final class Attack2 {
  static final double R=Attack1.R; static final Stuff W=Attack1.W,C=Attack1.C,O=Stuff.AIR;
  /** tunnel 20 long, s x s, in rock; craft across it, turned and moved by chance; do the ends join? */
  static void plate(String n,Town t,int[] box,int s,double tiltMax,boolean slant){
    Random r=new Random(3);int leak=0,N=300;String first="";double most=0,push=0;int wrong=0,faces=0;
    for(int i=0;i<N;i++){
      Town w0=new Town();w0.box(-1,-1,-1,20,s,s,C).box(0,0,0,19,s-1,s-1,O);
      double ang=tiltMax*(2*r.nextDouble()-1);double[] ax=slant?new double[]{r.nextGaussian(),r.nextGaussian(),r.nextGaussian()}:new double[]{0,0,1};
      double[] m={(box[0]+box[3]+1)/2.,(box[1]+box[4]+1)/2.,(box[2]+box[5]+1)/2.},at={10+r.nextDouble(),s/2.+r.nextDouble()-.5,s/2.+r.nextDouble()-.5};
      Land w=new Land("w",w0,new int[]{-1,-1,-1,20,s,s},Stance.still(),false),a=new Land("h",t,box,new Stance(m,at).turn(ang,ax[0],ax[1],ax[2]),true);
      Grids g=new Grids(new Space(w,a),101325,R,new double[3]);
      if(Attack1.joined(g,Attack1.pc(g,.5,s/2,s/2),Attack1.pc(g,19.5,s/2,s/2))){
        double f=flow(g,w,s);most=Math.max(most,f);
        if(leak++==0||f==most)first=String.format(Locale.ROOT,"turned %.1f about %.2f %.2f %.2f at %.2f %.2f %.2f",ang,ax[0],ax[1],ax[2],at[0],at[1],at[2]);
      }
      // what presses on the plate's two sides when one side has 1 bar more: by pressing(), if shut
      else { int p=Attack1.pc(g,.5,s/2,s/2);boolean[] L=new boolean[g.air.n];for(int q=0;q<g.air.n;q++)L[q]=q==p||Attack1.joined(g,p,q);
        int[] who=new int[64];double[] sh=new double[64];double[] v=new double[3];
        for(int c=0;c<a.holds.length;c++)if(a.wall(c))for(int d=0;d<6;d++){int e=a.cell(a.x(c)+Grids.D[d][0],a.y(c)+Grids.D[d][1],a.z(c)+Grids.D[d][2]);if(e>=0&&a.wall(e))continue;if(box[3]!=box[0]||d>1)continue;
          // only faces whose four corners' places lie in the tunnel
          boolean in=true;for(int k=0;k<4;k++){a.pose.world(a.x(c)+(d==0?1.05:-.05),a.y(c)+(k&1),a.z(c)+(k>>1),v);in&=v[1]>0&&v[2]>0&&v[1]<s&&v[2]<s;}if(!in)continue;
          int k=g.pressing(0,c,d,4,who,sh);double left=0,all=0;for(int j=0;j<k;j++){all+=sh[j];if(L[who[j]])left+=sh[j];}
          double[] o=a.pose.out(Grids.D[d][0],0,0);boolean should=o[0]<0;faces++;double bad=should?1-left:left+(1-all);push+=bad;if(bad>.3)wrong++;}
      }
    }
    System.out.printf(Locale.ROOT,"%s across a %dx%d tunnel: ends joined in %d of %d; worst lets through %.3f m2 of opening; e.g. %s%s%n",n,s,s,leak,N,most,first,faces>0?String.format(Locale.ROOT,"; plate faces that feel the wrong side or nothing over .3: %d of %d, mean share %.3f",wrong,faces,push/faces):"");
  }
  /** opening as a flow: kg/s after a small pressure difference, turned into m2 by conductance of a network (area/len) */
  static double flow(Grids g,Land w,int s){int n=g.air.n;double[] x=new double[n];int b=g.s.base[g.s.of.length-1];
    boolean[] fix=new boolean[n];for(int c=0;c<w.holds.length;c++){int p=g.piece[b+c];if(p<0)continue;if(w.x(c)==7){fix[p]=true;x[p]=1;}if(w.x(c)==14){fix[p]=true;x[p]=0;}}
    for(int t=0;t<1500;t++){double[] q=new double[n],d=new double[n];for(int l=0;l<g.air.k;l++){int i=g.air.a[l],j=g.air.b[l];if(i<0||j<0)continue;double f=g.air.area[l];q[i]+=f*x[j];d[i]+=f;q[j]+=f*x[i];d[j]+=f;}for(int i=0;i<n;i++)if(!fix[i]&&d[i]>0)x[i]=q[i]/d[i];}
    double f=0;for(int l=0;l<g.air.k;l++){int i=g.air.a[l],j=g.air.b[l];if(i<0||j<0)continue;if(fix[i]&&x[i]==1&&!(fix[j]&&x[j]==1))f+=g.air.area[l]*(x[i]-x[j]);else if(fix[j]&&x[j]==1&&!(fix[i]&&x[i]==1))f+=g.air.area[l]*(x[j]-x[i]);}return f;}
  static void ring(){
    // a shut world vessel 3x3 outside, 1x1 hollow, 12 long, 4 bar; a collar of a craft round it, not touching it
    for(boolean collar:new boolean[]{false,true}){
    Town t=Attack1.sky();t.box(0,0,0,11,2,2,C).box(1,1,1,10,1,1,O);
    Town c=Attack1.sky();c.box(0,0,0,0,4,4,W).box(0,1,1,0,3,3,O);
    Land w=new Land("w",t,new int[]{-5,-5,-5,16,7,7},Stance.still(),false),a=new Land("collar",c,new int[]{0,0,0,0,4,4},new Stance(new double[3],new double[]{collar?5:13,-1,-1}),true);
    Grids g=new Grids(new Space(w,a),101325,R,new double[3]);
    int b=g.s.base[1];for(int x=1;x<11;x++){int p=g.piece[b+w.cell(x,1,1)];if(p>=0)g.air.energy[p]*=4;}
    for(int i=0;i<100;i++)g.air.on(.002,1);
    double e=0;int k=0;for(int x=1;x<11;x++){int p=g.piece[b+w.cell(x,1,1)];if(p>=0){e+=g.air.over(p);k++;}}
    System.out.printf(Locale.ROOT,"shut vessel of the world at 303975 Pa over, a craft's ring %s: after .2 s %.0f Pa%n",collar?"round it":"beside it",e/k);}
  }
  static void gap(){
    // hull 5x5x5 with a gate of 3x3 that looks at a rock wall gap m off; 2 bar over inside: time to half, two lands against one grid of .2 m
    for(double gap:new double[]{.15,.2,.4,.6,3}){
    Town t=Attack1.sky();t.box(5,-3,-3,9,7,7,C);
    Town c=Attack1.sky();c.box(0,0,0,4,4,4,W).box(1,1,1,4,3,3,O);
    Land w=new Land("w",t,new int[]{-3,-3,-3,5,7,7},Stance.still(),false),a=new Land("h",c,new int[]{0,0,0,4,4,4},new Stance(new double[3],new double[]{-gap,0,0}),true);
    Space s=new Space(w,a);Grids g=new Grids(s,101325,R,new double[3]);
    List<Integer> in=new ArrayList<>();for(int i=0;i<a.holds.length;i++)if(!a.wall(i)&&a.holds[i]&&a.x(i)<4)in.add(g.piece[i]);
    for(int i:in){g.air.energy[i]*=3;g.air.mass[i]*=2.2;}
    double two=half(g.air,in,1);
    double one=Double.NaN;double h=.2;if(Math.abs(gap/h-Math.rint(gap/h))<1e-9){Fine f=new Fine(s,h,101325,R,new double[3]);List<Integer> q=new ArrayList<>();for(int i=0;i<f.piece.length;i++)if(f.piece[i]>=0&&f.who[i]<a.holds.length&&a.x(f.who[i])<4)q.add(f.piece[i]);for(int i:q){f.air.energy[i]*=3;f.air.mass[i]*=2.2;}one=half(f.air,q,h);}
    System.out.printf(Locale.ROOT,"gate of 9 m2, %.2f m from a wall (way round its rim %.1f m2): half empty after %.1f ms; one grid of .2 m %.1f ms%n",gap,12*gap,two*1e3,one*1e3);}
  }
  static double half(Air a,List<Integer> in,double h){double t=0;while(t<.6){double k=5e-4*h;a.on(k,1);t+=k;double m=0;for(int i:in)m+=a.over(i);if(m/in.size()<101325)return t;}return .6;}
  public static void main(String[] x){
    Town p=Attack1.sky();p.box(0,0,0,0,10,10,W);
    plate("plate 1 thick",p,new int[]{0,0,0,0,10,10},4,35,true);
    Town st=Attack1.sky();for(int i=0;i<11;i++)st.box(i,i,0,i,i,10,W);
    plate("slanting plate, blocks joined by edges",st,new int[]{0,0,0,10,10,10},4,20,true);
    Town st0=Attack1.sky();for(int i=0;i<11;i++)st0.box(i,i,0,i,i,10,W);
    plate("the same, hardly turned",st0,new int[]{0,0,0,10,10,10},4,1e-9,true);
    Town two=Attack1.sky();two.box(0,0,0,0,10,10,W);
    plate("plate, turned hardly",two,new int[]{0,0,0,0,10,10},4,3,true);
    ring();gap();
  }
}
