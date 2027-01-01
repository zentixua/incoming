package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.Consumer;
final class Examiner5 {
    static double from(Town t,double lo,double hi,java.util.function.DoubleFunction<Cases.Event> e){return Ways.from(t,lo,hi,e);}
    static Town frame(int kind,Stuff s){ // heavy deck 9 x 9 on four posts 8 high, one storey
        Town t=new Town().box(0,8,0,8,9,8,Stuffs.MASONRY);for(int x:new int[]{0,8})for(int z:new int[]{0,8})t.box(x,0,z,x,7,z,s);
        for(int z:new int[]{0,8})for(int k=0;k<8;k++){if(kind==1)t.set(k,k,z,s);if(kind==2&&k<4){t.set(k,k,z,s).set(4-k,4+k,z,s);}if(kind==3&&k<4){t.set(k,4+k,z,s).set(8-k,4+k,z,s);}if(kind==4){t.set(k/2,k,z,s).set(8-k/2,k,z,s);}if(kind==5)t.set(k+(k>3?1:0),k,z,s).set(4,4,z,s);if(kind==6&&k<7)t.set(k+1,k,z,Stuffs.GOODS);}
        return t;}
    public static void main(String[] a){
        String[] n={"no brace","full X half","K brace","knee braces 4 long","steep 2:1 braces","slant one joggle","slant of goods, not joined at the foot"};
        for(Stuff s:new Stuff[]{Stuffs.LOG,Stuffs.METAL})for(int k=0;k<7;k++){Town t=frame(k,s);System.out.printf(Locale.ROOT,"%s %-38s shake along %.3g g, across %.3g g; wind along %.3g m/s%n",s.name(),n[k],from(t,.005,50,g->new Cases.Shake(g,0)),from(t,.005,50,g->new Cases.Shake(g,4)),Math.sqrt(from(t,1,1e7,p->new Cases.Wind(p,0))/.6));}
        // a free wall: along and across, thick, L-shaped
        Town w=new Town().box(0,0,0,19,7,0,Stuffs.MASONRY),li=new Town().box(0,0,0,19,7,0,Stuffs.MASONRY).box(0,0,1,0,7,6,Stuffs.MASONRY);
        for(Town t:new Town[]{w,li})System.out.printf(Locale.ROOT,"wall 20x8 masonry%s: wind across %.3g / back %.3g m/s, along %.3g; shake across %.3g along %.3g g%n",t==w?"":" with a return",Math.sqrt(from(t,1,1e7,p->new Cases.Wind(p,4))/.6),Math.sqrt(from(t,1,1e7,p->new Cases.Wind(p,5))/.6),Math.sqrt(from(t,1,1e7,p->new Cases.Wind(p,0))/.6),from(t,.005,50,g->new Cases.Shake(g,4)),from(t,.005,50,g->new Cases.Shake(g,0)));
        // real walls left after losing roofs and side walls, pushed by 1 kg at 2..6 m
        for(int d:new int[]{2,4,6,10})for(double kg:new double[]{1,5,19}){int[][] at=Run.blocks(w);Run.Result r=Run.of(w,at,new Cases.Charge(kg,10,1,-d)),q=Run.of(w,at,new Cases.Charge(kg,-d,1,0));System.out.print(kg+"kg "+d+"m: front "+r.lost().size()+" end "+q.lost().size()+"; ");}
        System.out.println();
        // glass-footed pavilion and far charge
        Town g=new Town().house(0,0,7,7,3,Stuffs.GLASS,Stuffs.BOARDS);int[][] at=Run.blocks(g);for(int d:new int[]{10,20,40,80})System.out.print("glass pavilion 1 kg at "+d+" m: lost "+Run.of(g,at,new Cases.Charge(1,-d,1,3)).lost().size()+" of "+at[0].length+"; ");System.out.println();
        // time
        for(var e:new LinkedHashMap<String,Town>(){{put("Lbrick",Examiner.lshape(Stuffs.BRICK,Stuffs.CONCRETE));put("church",Examiner.church());put("big manor 31x21x3",manor(31,21,3));put("manor 41x41x4",manor(41,41,4));put("corridor of arches 80 long",cor());}}.entrySet()){int[][] q=Run.blocks(e.getValue());double best=1e9,worst=0,sum=0;int rounds=0;Random r=new Random(3);
            for(int k=0;k<60;k++){int i=r.nextInt(q[0].length),x=q[0][i],y=q[1][i],z=q[2][i];Run.Result o=Run.of(e.getValue(),q,k%2==0?new Cases.Take(Examiner.b(x-4,Math.max(0,y-3),z-4,x+4,y+3,z+4)):new Cases.Shake(.4,0));if(k<20)continue;sum+=o.ms();worst=Math.max(worst,o.ms());rounds=Math.max(rounds,o.stand().rounds);}
            System.out.printf(Locale.ROOT,"%-28s %d blocks: mean %.1f ms, worst %.1f, rounds to %d%n",e.getKey(),q[0].length,sum/40,worst,rounds);}
    }
    static Town manor(int w,int d,int f){Town t=new Town();for(int s=0;s<f;s++){int y=5*s;for(int x=0;x<w;x+=10)t.box(x,y,0,x,y+3,d-1,Stuffs.BRICK);for(int z=0;z<d;z+=10)t.box(0,y,z,w-1,y+3,z,Stuffs.BRICK);for(int x=5;x<w;x+=10)for(int z=0;z<d;z+=10)t.box(x,y,z,x,y+1,z,Stuff.AIR);for(int z=5;z<d;z+=10)for(int x=0;x<w;x+=10)t.set(x,y+1,z,Stuffs.GLASS);t.box(0,y+4,0,w-1,y+4,d-1,Stuffs.BOARDS);}return t;}
    static Town cor(){Town t=new Town();for(int x=0;x<80;x+=5)t.box(x,0,0,x,4,0,Stuffs.LOG).box(x,0,6,x,4,6,Stuffs.LOG);return t.box(0,5,0,79,5,6,Stuffs.BOARDS);}
}
