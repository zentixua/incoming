package solidb;

import static ua.zentix.base.api.Material.*;

import java.util.*;
import java.util.function.Supplier;

/** Buildings and cases of a fresh referee who was asked to refute the law (his own code for the buildings), kept as a trial. Argument: cases, losses, blows, ladder. */
final class Referee {
  static Site arches(){ Site t=new Site(); // aqueduct, 3 stepped arches
    for(int q=0;q<4;q++) t.box(q*8,0,0,q*8+1,6,1,MASONRY);
    for(int q=0;q<3;q++){int x=q*8+2; for(int k=0;k<3;k++){ t.box(x+k,7+k>9?9:7+k,0,x+k,9,1,MASONRY); t.box(x+5-k,7+k,0,x+5-k,9,1,MASONRY);} }
    return t.box(0,7,0,25,9,1,MASONRY).box(3,7,0,6,7,1,null).box(11,7,0,14,7,1,null).box(19,7,0,22,7,1,null).box(0,10,0,25,10,1,ROCK);}
  static Site dome(){ Site t=new Site(); for(int x=-7;x<=7;x++)for(int y=0;y<=7;y++)for(int z=-7;z<=7;z++){double r=Math.sqrt(x*x+y*y+z*z); if(r>=6.3&&r<7.4)t.set(x,y,z,BRICK);} return t.box(0,0,-7,0,1,-6,null);}
  static Site overhang(){ Site t=new Site().box(4,0,4,6,11,6,CONCRETE); for(int f=0;f<3;f++)t.box(1-f/2,3+4*f,1-f/2,9+f/2,3+4*f,9+f/2,CONCRETE); return t.walls(1,4,1,9,6,9,GLASS).walls(1,8,1,9,10,9,BOARDS);}
  static Site spiral(){ Site t=new Site().box(0,0,0,0,18,0,LOG); int[][] r={{1,0},{1,1},{0,1},{-1,1},{-1,0},{-1,-1},{0,-1},{1,-1}}; for(int i=0;i<18;i++){int[] d=r[i%8];t.set(d[0],i,d[1],BOARDS);t.set(2*d[0],i,2*d[1],BOARDS);} return t;}
  static Site pagoda(){ Site t=new Site(); for(int f=0;f<4;f++){int y=f*4,h=4-f; t.walls(-h,y,-h,h,y+2,h,BOARDS); for(int s:new int[]{-h,h})for(int u:new int[]{-h,h})t.box(s,y,u,s,y+2,u,LOG); t.box(-h-2,y+3,-h-2,h+2,y+3,h+2,BOARDS);} return t.box(0,0,0,0,18,0,LOG).box(0,0,-4,0,1,-4,null);}
  static Site ell(){ Site t=new Site(); for(int f=0;f<2;f++){int y=4*f; t.walls(0,y,0,14,y+2,5,BRICK).walls(0,y,5,5,y+2,14,BRICK).box(0,y+3,0,14,y+3,5,CONCRETE).box(0,y+3,5,5,y+3,14,CONCRETE).box(2,y,5,3,y+1,5,null);} return t.box(7,0,0,7,1,0,null).set(10,1,0,GLASS).set(0,1,9,GLASS);}
  static Site twins(){ Site t=new Site().walls(0,0,0,3,20,3,MASONRY).walls(14,0,0,17,20,3,MASONRY).box(4,14,1,13,14,2,BOARDS); return t.box(4,15,1,13,15,1,FENCE).box(0,21,0,3,21,3,CONCRETE).box(14,21,0,17,21,3,CONCRETE);}
  static Site lamps(){ Site t=new Site().walls(0,0,0,10,9,10,BRICK).box(0,10,0,10,10,10,BOARDS); for(int x=2;x<9;x+=3)for(int z=2;z<9;z+=3){t.box(x,6,z,x,9,z,METAL);t.set(x,5,z,TRIFLE);} return t.box(5,0,0,5,1,0,null);}
  static Site metalhall(){ Site t=new Site().box(0,5,0,12,5,8,ROOF); for(int x=0;x<=12;x+=4)for(int z:new int[]{0,8})t.box(x,0,z,x,4,z,METAL); return t.walls(0,0,0,12,2,8,GOODS).box(3,0,0,4,1,0,null);}
  static Site tee(){ return new Site().box(0,0,0,1,6,1,CONCRETE).box(-5,7,-1,6,7,2,BRICK).box(-5,8,-1,-4,9,2,SOIL).box(5,8,-1,6,9,2,SOIL).box(12,0,0,13,1,1,BRICK);}
  record H(String n,Supplier<Site> f,double x,double y,double z){}
  static final List<H> ALL=List.of(new H("arches",Referee::arches,4.5,.5,.5),new H("dome",Referee::dome,.5,1.5,.5),new H("overhang",Referee::overhang,2.5,4.5,2.5),new H("spiral",Referee::spiral,1.5,.5,1.5),new H("pagoda",Referee::pagoda,2.5,.5,1.5),new H("ell",Referee::ell,3.5,.5,2.5),new H("twins",Referee::twins,1.5,.5,1.5),new H("lamps",Referee::lamps,3.5,.5,4.5),new H("metalhall",Referee::metalhall,6.5,.5,4.5),new H("tee",Referee::tee,8.5,.5,.5));

    /** Blocks that stand and have no way to the ground or to what the place holds. */
    static int hover(Site s) { return s.s.adrift().size(); }

    /** What more falls if all is asked again and nothing was touched. */
    static int again(Site s) { int had = s.fell.size(); s.fall(); return s.fell.size() - had; }

    static void say(String f, Object... o) { System.out.println(String.format(Locale.ROOT, f, o)); }

    static void one(String what, Site s, int... b) {
        s.found();
        for (int k = 0; k < b.length; k += 6) s.take(b[k], b[k + 1], b[k + 2], b[k + 3], b[k + 4], b[k + 5]);
        s.fall();
        int lost = s.lost(), h = hover(s);
        say("%-62s falls %4d of %4d, hovers %d, more if asked again %d", what, lost, s.size() - s.taken.size(), h, again(s));
    }

    static Site leafy(ua.zentix.base.api.Material beam, double felt) {
        Site s = new Site().box(-20, 3, 0, 20, 6, 0, beam).box(-20, 0, 0, -20, 2, 0, LEAVES).box(20, 0, 0, 20, 2, 0, LEAVES).box(-1, 0, 0, 1, 2, 0, BRICK).found();
        s.s.felt = felt;
        return s.take(-1, 0, 0, 1, 0, 0).fall();
    }

    public static void main(String[] a) {
        Site.strength = Double.parseDouble(System.getProperty("strength", "1"));
        say("at %.2f of the strength", Site.strength);
        if (a[0].equals("cases")) {
            one("hall, its layer y = 2 taken", Homes.hall(), 0, 2, 0, 14, 2, 14);
            one("cabin, its layer y = 1", Homes.cabin(), 0, 1, 0, 8, 1, 6);
            one("village house, its layer y = 3", Homes.village(), 0, 3, 0, 6, 3, 6);
            one("post of boards 6 high, its foot", new Site().box(0, 0, 0, 0, 5, 0, BOARDS), 0, 0, 0, 0, 0, 0);
            one("T of brick, one arm taken", new Site().box(0, 0, 0, 0, 4, 0, BRICK).box(-6, 5, 0, 6, 5, 0, BRICK).set(40, 0, 0, BRICK), 1, 5, 0, 6, 5, 0);
            one("spiral stair, a step", spiral(), 0, 12, 0, 1, 14, 0);
            one("tee, its foot on one side", tee(), 0, 0, 0, 0, 2, 1);
            one("tee, a heavy arm's end", tee(), 5, 7, 2, 8, 8, 4);
            one("tee, more of that arm", tee(), 3, 7, 2, 9, 9, 6);
            for (var m : List.of(METAL, LOG)) say("beam of %s on leaves without its pier: round the loss only, falls %d; the whole, falls %d", m.name(), leafy(m, .25).lost(), leafy(m, 0).lost());
        }
        if (a[0].equals("losses")) ALL.parallelStream().map(h -> {
            Random r = new Random(h.n().hashCode());
            int hover = 0, again = 0, moreAgain = 0, turned = 0, back = 0, backs = 0, stuck = 0, less = 0, falls = 0;
            List<Long> keys = new ArrayList<>(new TreeSet<>(h.f().get().put.keySet()));
            int runs = 30;
            for (int k = 0; k < runs; k++) {
                long at = keys.get(r.nextInt(keys.size()));
                int x = Site.kx(at), y = Site.ky(at) / (1 + r.nextInt(3)), z = Site.kz(at), e = 1 + r.nextInt(3), f = 1 + r.nextInt(2);
                Site s = h.f().get().found().take(x, y, z, x + e, y + e, z + e).fall(), t = h.f().get().found().take(x - f, y, z - f, x + e + f, y + e + f, z + e + f).fall();
                int q = 1 + r.nextInt(3);
                boolean m = r.nextBoolean();
                Site u = h.f().get().moved(q, m, 0, 0).found();
                for (int i : s.taken) { int[] p = Site.spot(q, m, 0, 0, s.s.x[i], s.s.z[i]); u.take(p[0], s.s.y[i], p[1], p[0], s.s.y[i], p[1]); }
                u.fall();
                TreeSet<Long> want = new TreeSet<>();
                for (long l : s.places()) { int[] p = Site.spot(q, m, 0, 0, Site.kx(l), Site.kz(l)); want.add(Site.key(p[0], Site.ky(l), p[1])); }
                if (Laws.apart(want, u.places()) > 0) turned++;
                if (s.lost() > 0) falls++;
                TreeSet<Long> gone = t.places();
                for (int i : t.taken) gone.add(Site.key(t.s.x[i], t.s.y[i], t.s.z[i]));
                TreeSet<Long> left = s.places();
                left.removeAll(gone);
                back += left.size();
                if (!left.isEmpty()) backs++;
                int n0 = s.lost() + s.taken.size();
                if (n0 - gone.size() > Math.max(20, .1 * n0)) less++;
                hover += hover(s) + hover(t);
                stuck += s.s.stuck + t.s.stuck + u.s.stuck;
                int g = again(s) + again(t);
                again += g;
                if (g > 0) moreAgain++;
            }
            return String.format("%-10s %d losses, %d with a fall, each then made larger; hover %d; more if asked again %d; turned apart %d; clearly less by the larger %d, blocks it spared %d in %d; stuck %d", h.n(), runs, falls, hover, again, turned, less, back, backs, stuck);
        }).forEachOrdered(System.out::println);
        if (a[0].equals("blows")) ALL.parallelStream().map(h -> {
            Site s = h.f().get().found();
            StringBuilder b = new StringBuilder(String.format("%-10s", h.n()));
            int top = 0, hover = 0, again = 0;
            double drop = 0, ms = 0;
            for (double kg = .5; kg < 19.5; kg *= 1.16) {
                s.again().blow(h.x(), h.y(), h.z(), kg).fall();
                int l = s.lost();
                b.append(String.format("%4d", l));
                top = Math.max(top, l);
                if (top > 0) drop = Math.max(drop, 1 - l / (double) top);
                ms = Math.max(ms, s.msBlow + s.msFall);
                hover += hover(s);
                again += again(s);
            }
            return b + String.format(Locale.ROOT, "  deepest drop %.0f %%; hover %d; more if asked again %d; stuck %d; longest %.0f ms", 100 * drop, hover, again, s.s.stuck, ms);
        }).forEachOrdered(System.out::println);
        if (a[0].equals("ladder")) ALL.parallelStream().map(h -> {
            // a greater charge takes at least what every smaller one on a fixed ladder takes
            Site s = h.f().get().found();
            TreeSet<Long> sum = new TreeSet<>();
            StringBuilder b = new StringBuilder(String.format("%-10s", h.n()));
            double ms = 0;
            for (double kg = .5; kg < 19.5; kg *= 1.16) {
                s.again().blow(h.x(), h.y(), h.z(), kg).fall();
                ms += s.msBlow + s.msFall;
                sum.addAll(s.places());
                s.again();
                for (long l : sum) s.take(Site.kx(l), Site.ky(l), Site.kz(l), Site.kx(l), Site.ky(l), Site.kz(l));
                s.fall();
                ms += s.msFall;
                sum.addAll(s.places());
                b.append(String.format("%4d", sum.size()));
            }
            return b + String.format(Locale.ROOT, "  all 26 rungs %.0f ms", ms);
        }).forEachOrdered(System.out::println);
    }
}
