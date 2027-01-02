package ua.zentix.destruction.law;
import java.util.*;
final class Crop {
  static final Stuff K=Stuffs.BRICK,B=Stuffs.BOARDS,C=Stuffs.CONCRETE,L=Stuffs.LOG,S=Stuffs.MASONRY,A=Stuff.AIR;
  static String lost(Town t,List<int[]> at,int[] c,double kg){ try { Two w=Two.of(t,at,c,kg); return w.push+"/"+w.off.lost()+"/"+w.on.lost(); } catch(Throwable e){ Throwable q=e; while(q.getCause()!=null) q=q.getCause(); return q.getClass().getSimpleName(); } }
  static Set<Long> set(Stand s,boolean turn){ Set<Long> g=new HashSet<>(); for(int i=0;i<s.n;i++) if(!s.here[i]) g.add(turn?Town.key(s.z[i],s.y[i],s.x[i]):Town.key(s.x[i],s.y[i],s.z[i])); return g; }
  public static void main(String[] a){
    // crops of a high shaft
    for(Stuff w:new Stuff[]{B,K}) for(int[] r:new int[][]{{0,39},{0,20},{0,12},{10,20},{14,18},{16,17}}){ Town t=new Town().house(0,0,9,9,40,w,w); int m=(r[0]+r[1])/2; StringBuilder s=new StringBuilder("shaft "+w.name()+" 40 high, listed y "+r[0]+".."+r[1]+":"); for(double kg:new double[]{.5,1,2,4}) s.append(" "+kg+"="+lost(t,Edge.at(t,0,r[0],0,8,r[1],8),new int[]{4,m,4},kg)); System.out.println(s); }
    // a long hall of which a slice is listed, along x and along z
    for(Stuff w:new Stuff[]{K,B}) for(double kg:new double[]{2,8}) { Town x=new Town(),z=new Town(); for(Town t:new Town[]{x,z}){ t.ground=Stuffs.SOIL; } x.house(0,0,40,9,4,w,w); z.house(0,0,9,40,4,w,w); Two p=Two.of(x,Edge.at(x,14,0,0,26,4,8),new int[]{20,1,4},kg),q=Two.of(z,Edge.at(z,0,0,14,8,4,26),new int[]{4,1,20},kg); Set<Long> g=set(p.on,false),h=set(q.on,true),g0=set(p.off,false),h0=set(q.off,true); int d=0,d0=0; for(long v:g) if(!h.contains(v)) d++; for(long v:h) if(!g.contains(v)) d++; for(long v:g0) if(!h0.contains(v)) d0++; for(long v:h0) if(!g0.contains(v)) d0++; System.out.println("hall "+w.name()+" slice along x / z "+kg+" kg: "+p.on.lost()+"/"+q.on.lost()+" differ "+d+" (without the rule "+d0+")"); }
    // screens by themselves, listed slices
    for(int cut:new int[]{5,8}){ Town x=new Town().box(0,0,0,30,3,0,B).box(15,0,1,15,3,1,K),z=new Town().box(0,0,0,0,3,30,B).box(1,0,15,1,3,15,K); for(double kg:new double[]{1,2,4}){ Two p=Two.of(x,Edge.at(x,15-cut,0,0,15+cut,3,1),new int[]{15,1,-3},kg),q=Two.of(z,Edge.at(z,0,0,15-cut,1,3,15+cut),new int[]{-3,1,15},kg); System.out.println("screen +-"+cut+" "+kg+": "+p.push+" "+p.off.lost()+"/"+p.on.lost()+" and "+q.off.lost()+"/"+q.on.lost()); } }
    // diagonal walls between piers
    for(int n:new int[]{4,6}) for(double kg:new double[]{.5,1,2,4,8}){ Town d=new Town(),s=new Town(); for(int k=0;k<=n;k++){ Stuff w=k==0||k==n?K:B; d.box(k,0,k,k,3,k,w); s.box(k,0,0,k,3,0,w); } d.box(0,4,0,n,4,n,B); s.box(0,4,-2,n,4,2,B); Two p=Two.of(d,Edge.at(d,0,0,0,n,4,n),new int[]{n/2+1,1,n/2-2},kg),q=Two.of(s,Edge.at(s,0,0,-2,n,4,2),new int[]{n/2,1,-2},kg); int pd=0,ps=0,pd0=0,ps0=0; for(int i=0;i<p.on.n;i++) if(p.on.stuff[i]==K){ if(!p.on.here[i])pd++; if(!p.off.here[i])pd0++; } for(int i=0;i<q.on.n;i++) if(q.on.stuff[i]==K){ if(!q.on.here[i])ps++; if(!q.off.here[i])ps0++; } System.out.println("wall of boards "+n+" between brick piers "+kg+" kg: aslant push "+p.push+" piers "+pd0+">"+pd+", straight push "+q.push+" piers "+ps0+">"+ps+" of 8"); }
    // which cell a diagonal wall leans on
    Town d=new Town(); for(int k=0;k<=5;k++) d.box(k,0,k,k,4,k,k==0||k==5?K:B); int h=Break.holds(d,2,1,2,0,4,new int[1]); System.out.println("diagonal wall, block 2,1,2, pushed +z, held along +x after "+h+" -> asked cell "+(2+h)+",1,2 is "+d.at(2+h,1,2).name()+"; what holds it is at "+(2+h)+",1,"+(2+h)+" "+d.at(2+h,1,2+h).name());
  }
}
