package ua.zentix.destruction.law;
import java.util.*; import java.util.stream.*;
final class Ref {
  static final Stuff W=Stuffs.BOARDS,L=Stuffs.LOG,B=Stuffs.BRICK,M=Stuffs.MASONRY,C=Stuffs.CONCRETE,G=Stuffs.GLASS,O=Stuff.AIR,D=Stuffs.DOOR,I=Stuffs.METAL,F=Stuffs.FENCE;
  record S(String n, Town t, int[] take, int[] at, double kg, double g) {}
  static Town rooms(Stuff w, Stuff f) { Town t=new Town();
    for(int s=0;s<2;s++){int y=4*s; t.box(0,y,0,18,y+2,12,w).box(1,y,1,17,y+2,11,O).box(5,y,1,5,y+2,11,w).box(6,y,4,17,y+2,4,w).box(12,y,5,12,y+2,11,w);
      t.box(5,y,2,5,y+1,2,D).box(9,y,4,9,y+1,4,D).box(12,y,8,12,y+1,8,D); for(int x:new int[]{3,9,15})t.set(x,y+1,0,G).set(x,y+1,12,G); t.box(0,y+3,0,18,y+3,12,f);}
    return t.box(8,0,0,8,1,0,D); }
  static Town mixed() { Town t=new Town().box(0,0,0,12,3,9,M).box(1,0,1,11,3,8,O).box(0,4,0,12,4,9,C).box(0,5,0,12,7,9,W).box(1,5,1,11,7,8,O).box(0,8,0,12,8,9,W);
    for(int x:new int[]{0,6,12})for(int z:new int[]{0,9})t.box(x,5,z,x,7,z,L); t.box(3,1,0,5,2,0,G).box(8,6,0,10,6,0,G).box(6,0,1,6,3,1,I).box(6,0,8,6,3,8,I);
    t.box(13,4,2,16,4,7,W).box(16,0,2,16,3,2,F).box(16,0,7,16,3,7,F).box(2,9,2,4,13,4,B).box(3,9,3,3,13,3,O);
    return t.box(9,0,0,9,1,0,O); }
  static Town two(boolean link, int dz) { Town t=new Town().box(0,20,0,8,24,6,W).box(1,21,1,7,23,5,O).box(12,20,dz,20,24,6+dz,B).box(13,21,1+dz,19,23,5+dz,O); if(link)t.box(9,22,3,11,22,3,W); return t; }
  static Town stack() { return new Town().box(0,30,0,6,30,6,M).box(0,12,0,6,12,6,W).box(3,0,3,3,2,3,L); }
  static Town balcony() { Town t=Scenes.home(1); return t.box(17,4,2,20,4,8,C).box(20,5,2,20,5,8,F).box(17,9,2,19,9,8,W); }
  static List<S> all() { int[] p={9,1,2}; List<S> l=new ArrayList<>();
    for(int h=0;h<3;h++){Stuff w=new Stuff[]{W,B,M}[h],f=h==1?C:W; String n=w.name(); l.add(new S("rooms "+n+" 3kg small",rooms(w,f),null,new int[]{3,1,6},3,0)); l.add(new S("rooms "+n+" 6kg big",rooms(w,f),null,new int[]{9,1,8},6,0)); l.add(new S("rooms "+n+" up 4kg",rooms(w,f),null,new int[]{15,5,8},4,0)); l.add(new S("rooms "+n+" wall cut+2kg",rooms(w,f),new int[]{1,0,0,4,2,0},new int[]{3,1,6},2,0)); l.add(new S("rooms "+n+" cut",rooms(w,f),new int[]{0,0,0,18,2,5},null,0,0));}
    for(double k:new double[]{2,5,10})l.add(new S("mixed "+k,mixed(),null,new int[]{3,1,4},k,0));
    l.add(new S("mixed cut front",mixed(),new int[]{0,0,0,12,3,3},null,0,0)); l.add(new S("mixed shaken",mixed(),null,null,0,1.5)); l.add(new S("mixed iron posts",mixed(),new int[]{6,0,1,6,3,8},null,0,0));
    l.add(new S("air pair, cut 1",two(false,0),new int[]{4,20,0,4,24,6},null,0,0)); l.add(new S("air pair, link mined",two(true,0),new int[]{10,22,3,10,22,3},null,0,0)); l.add(new S("air pair, block of it",two(true,0),new int[]{4,20,3,4,20,3},null,0,0)); l.add(new S("air pair 3kg in one",two(false,0),null,new int[]{4,21,3},3,0)); l.add(new S("air pair shaken",two(true,2),null,null,0,1));
    l.add(new S("slab cut over slab",stack(),new int[]{3,30,0,3,30,6},null,0,0)); l.add(new S("slab cut uneven",stack(),new int[]{2,30,0,2,30,6},null,0,0));
    l.add(new S("balcony front",balcony(),new int[]{16,0,0,16,3,10},null,0,0)); l.add(new S("balcony 5kg",balcony(),null,new int[]{12,1,5},5,0)); 
    for(double k:new double[]{8,10,12,14,17,19})l.add(new S("stone home "+k,Scenes.home(2),null,new int[]{4,1,5},k,0));
    return l; }
  static Set<Long> keys(Collection<int[]> c){Set<Long> s=new HashSet<>();for(int[] b:c)s.add(Town.key(b[0],b[1],b[2]));return s;}
  static int[] tb(int[] b,int k){if(b==null)return null;int[] p=Sharp.turn(new int[]{b[0],b[1],b[2]},k),q=Sharp.turn(new int[]{b[3],b[4],b[5]},k);return new int[]{Math.min(p[0],q[0]),p[1],Math.min(p[2],q[2]),Math.max(p[0],q[0]),q[1],Math.max(p[2],q[2])};}
  static String go(S s){List<int[]> at=Look.blocks(s.t);Set<Long> r=keys(Door.lost(s.t,at,s.take,s.at,s.kg,s.g,1)),h=keys(Door.lost(s.t,at,s.take,s.at,s.kg,s.g,.5));
    StringBuilder o=new StringBuilder(String.format("%-26s %5d lost %4d | half step %4d off %3d | untouched %d | turned off",s.n,at.size(),r.size(),h.size(),Judge.off(r,h),s.take==null&&s.at==null?-1:Door.lost(s.t,at,null,null,0,0,1).size()));
    if(s.g==0)for(int k=1;k<8;k+=2){Town u=new Town();List<int[]> ut=new ArrayList<>();for(int[] b:at){int[] w=Sharp.turn(b,k);u.set(w[0],w[1],w[2],s.t.at(b[0],b[1],b[2]));ut.add(w);}Collections.shuffle(ut,new Random(k));
      Set<Long> x=keys(Door.lost(u,ut,tb(s.take,k),s.at==null?null:Sharp.turn(s.at,k),s.kg,0,1)),w=new HashSet<>();for(long b:r){int[] z=Sharp.turn(new int[]{(int)(b>>40)-4096,(int)(b>>20&0xFFFFF)-4096,(int)(b&0xFFFFF)-4096},k);w.add(Town.key(z[0],z[1],z[2]));}o.append(" "+Judge.off(x,w));}
    return o.toString();}
  public static void main(String[] a){List<S> l=all();int f=Integer.parseInt(a[0]),t=Math.min(l.size(),Integer.parseInt(a[1]));IntStream.range(f,t).parallel().forEach(i->System.out.println(i+" "+go(l.get(i))));}
}
