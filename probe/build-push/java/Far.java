package ua.zentix.destruction.law;
import java.util.*;
import ua.zentix.laws.front.OneFront; import ua.zentix.laws.seam.Front;
final class Far {
  static double ms; static Blown last;
  /** house alone on bare ground, charge at (ox,oy,oz) in its numbers */
  static Front.Field field(Houses.Kind h, int ox,int oy,int oz, Front.Curve c) {
    if (Boolean.getBoolean("open")) { double T=c.peak(1); return new Front.Field(){ public void breaks(Front.Each e){} public Front.Brings brings(int x,int y,int z,int k){ int[] D=new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}[k]; double dx=x+D[0]-ox,dy=y+D[1]-oy,dz=z+D[2]-oz,r=Math.sqrt(dx*dx+dy*dy+dz*dz),p=c.peak(r),cos=Math.max(0,-(dx*D[0]+dz*D[2]+dy*D[1])/r); return new Front.Brings(Math.rint(Bends.onFace(p,cos)),c.push(r),Math.E*c.push(r)/p,Math.rint(r/380*1e6)/1e6,1); } }; }
    Front.Land land=new Front.Land(){ public Stuff at(int x,int y,int z){return h.town().at(x,y,z);} public int top(int x,int z){ for(int y=h.high()-1;y>=0;y--) if(x>=0&&z>=0&&x<h.wide()&&z<h.deep()&&h.town().at(x,y,z)!=Stuff.AIR) return y; return -1;} public int low(){return -4;} public int high(){return h.high();} };
    OneFront.Wave w=new OneFront.Wave(){public double peak(double r){return c.peak(r);} public double impulse(double r){return c.push(r);}};
    int reach=(int)Math.ceil(Math.hypot(Math.hypot(Math.max(Math.abs(ox),Math.abs(ox-h.wide()+1)),Math.max(Math.abs(oz),Math.abs(oz-h.deep()+1))),Math.max(oy,Math.abs(oy-h.high()))))+3;
    return Doors.TheFront.run(land,ox,oy,oz,c,reach); }
  static List<Blown.Gone> wash(Houses.Kind h, int ox,int oy,int oz, Front.Curve c, double fine) { long a0=System.nanoTime(); var f=field(h,ox,oy,oz,c); long a1=System.nanoTime(); front=(a1-a0)/1e6;
    Stand s=new Stand(h.town(),h.at()[0].clone(),h.at()[1].clone(),h.at()[2].clone());
    long t0=System.nanoTime(); rest=(t0-a1)/1e6;
    Blown b=new Blown(h.town(),s,new Wash(new int[]{ox,oy,oz},c,(i,k)->f.brings(h.at()[0][i],h.at()[1][i],h.at()[2][i],k)),fine,true);
    long t1=System.nanoTime(); walls=(t1-t0)/1e6;
    var l=b.answer(); ms=(System.nanoTime()-t0)/1e6; last=b; return l;
  }
  /** ms: the front's field from a charge 100 blocks off, the building's state at rest, the loop */
  static double front, rest, walls;
  static String say(Houses.Kind h, List<Blown.Gone> l){ int f=0,p=0,roof=0; for(var g:l){ if(g.fell())f++; if(h.town().at(g.x(),g.y(),g.z()).form()==Stuff.Form.PANE)p++; if(g.y()==h.high()-1)roof++; } return String.format(Locale.ROOT,"lost %4d (panes %d roof %d fell %d) end %.3f, loop %.0f ms all %.0f",l.size(),p,roof,f,last==null?0:last.end-(0),walls,ms); }
  public static void main(String[] a) {
    for (int i : new int[]{3,5,7,9}) for (double[] q : new double[][]{{100,45},{500,75},{500,52}}) { var h=Houses.kinds()[i]; int d=(int)q[1]; double kg=1.8*q[0]; String s=String.format("%-8s %4.0f kg %2d m",h.name(),q[0],d);
      for(int k=0;k<2;k++){ Stand st=new Stand(h.town(),h.at()[0].clone(),h.at()[1].clone(),h.at()[2].clone()); long t0=System.nanoTime(); Blown b=new Blown(h.town(),st,new int[]{-d,1,5},kg,1,true,null,k==0); int n=b.answer().size(); s+=String.format(" %s %d (%.0f ms)",k==0?"dry":"gas",n,(System.nanoTime()-t0)/1e6);} 
      var l=wash(h,-d,1,5,Doors.tnt(kg),1); System.out.println(s+" wash "+say(h,l)); l=wash(h,-d,1,5,Doors.tnt(kg),.5); System.out.println("      half step "+say(h,l)); }
  }
}
