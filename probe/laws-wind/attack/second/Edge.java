package ua.zentix.destruction.law;
import java.util.*;
/** Directed: where the reading suggests trouble. */
final class Edge {
    static final Stuff K=Stuffs.BRICK,S=Stuffs.MASONRY,C=Stuffs.CONCRETE,B=Stuffs.BOARDS,L=Stuffs.LOG,R=Stuffs.ROCK,A=Stuff.AIR,E=Stuffs.SOIL,G=Stuffs.GLASS,M=Stuffs.METAL;
    static void one(String n,Town t,List<int[]> at,int[] c,double... kg){ StringBuilder s=new StringBuilder(String.format("%-46s %4d:",n,at.size())); for(double k:kg) try { Two w=Two.of(t,at,c,k); s.append(" "+k+"="+w.push+"/"+w.off.lost()+"/"+w.on.lost()+(w.back()>0?" BACK"+w.back():"")); } catch(Throwable e){ Throwable q=e; while(q.getCause()!=null) q=q.getCause(); s.append(" "+k+" THROW "+q.toString().split("\n")[0]+" "+Arrays.toString(Arrays.copyOf(q.getStackTrace(),3))); break; } System.out.println(s); }
    static List<int[]> at(Town t,int x0,int y0,int z0,int x1,int y1,int z1){ List<int[]> l=new ArrayList<>(); for(int x=x0;x<=x1;x++)for(int y=y0;y<=y1;y++)for(int z=z0;z<=z1;z++) if(t.at(x,y,z)!=A&&!t.at(x,y,z).name().equals("air")) l.add(new int[]{x,y,z}); return l; }
    public static void main(String[] a){
        double[] kg={.5,1,2,4,8,16,32};
        // walls of natural rock on rock, land not listed
        Town t=new Town(); t.ground=R; t.house(0,0,9,9,4,R,R); one("rock house on rock ground",t,at(t,0,0,0,8,4,8),new int[]{4,0,4},kg);
        t=new Town(); t.ground=E; t.house(0,0,9,9,4,E,E); one("soil house on soil",t,at(t,0,0,0,8,4,8),new int[]{4,0,4},kg);
        t=new Town(); t.ground=E; t.house(0,0,9,9,4,R,R); one("rock house on soil",t,at(t,0,0,0,8,4,8),new int[]{4,0,4},kg);
        // a brick house that runs on in brick not listed (a street cut by what was listed)
        for(Stuff w:new Stuff[]{K,C,B}){ t=new Town(); t.house(0,0,40,9,4,w,w); one("long hall "+w.name()+", a third listed",t,at(t,14,0,0,26,4,8),new int[]{20,1,4},kg); }
        t=new Town(); t.house(0,0,9,9,40,K,K); one("shaft 40 high, 5 listed from y=15",t,at(t,0,15,0,8,20,8),new int[]{4,17,4},kg);
        t=new Town(); t.box(0,-20,0,8,4,8,K).box(1,-20,1,7,3,7,A); one("brick shaft in the ground, over ground listed",t,at(t,0,0,0,8,4,8),new int[]{4,1,4},kg);
        t=new Town(); t.box(0,0,0,40,4,0,K).box(20,0,1,20,4,1,K); one("wall 41 long with one rib",t,at(t,0,0,0,40,4,1),new int[]{20,1,-2},kg);
        for(int w:new int[]{13,14,24,26,30}){ t=new Town(); t.house(0,0,w,w,4,K,C); one("hall "+w+" square 4 high",t,at(t,0,0,0,w,4,w),new int[]{w/2,1,w/2},1,4,16); }
    }
}
