package ua.zentix.destruction.law;
import java.util.*;
final class Houses {
  record Kind(String name, Town town, int[][] at, int wide, int deep, int high) {}
  static Kind kind(String name, Town was) { Town t = new Town(); java.util.Map<Stuff,Stuff> even = new java.util.HashMap<>(); for (int[] b : Trial.blocks(was)) t.set(b[0], b[1], b[2], even.computeIfAbsent(was.at(b[0], b[1], b[2]), Stuff::even)); List<int[]> l = Trial.blocks(t); l.sort(Comparator.<int[]>comparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2])); int[][] at=new int[3][l.size()]; for(int i=0;i<l.size();i++) for(int k=0;k<3;k++) at[k][i]=l.get(i)[k]; return new Kind(name,t,at,max(at[0]),max(at[2]),max(at[1])); }
  static int max(int[] a){int m=0;for(int v:a)m=Math.max(m,v+1);return m;}
    /** So many storeys of three and a floor; bearing walls across every {@code bay}, a wall along the middle, windows in the long sides. */
    static Town flats(int storeys, int long_, int deep, int bay, Stuff wall, Stuff floor) {
        Town t = new Town();
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            t.box(0, y, 0, deep - 1, y + 2, long_ - 1, wall).box(1, y, 1, deep - 2, y + 2, long_ - 2, Stuff.AIR);
            for (int z = bay; z < long_ - 1; z += bay) t.box(1, y, z, deep - 2, y + 2, z, wall);
            t.box(deep / 2, y, 1, deep / 2, y + 2, long_ - 2, wall);
            for (int z = bay / 2; z < long_ - 1; z += bay) {
                for (int x : new int[]{0, deep - 1}) t.box(x, y + 1, z, x, y + 1, z + 1, Stuffs.GLASS);
                t.box(deep / 2, y, z, deep / 2, y + 1, z, Stuff.AIR);
            }
            t.box(0, y + 3, 0, deep - 1, y + 3, long_ - 1, floor);
        }
        t.box(0, 0, bay / 2, 0, 1, bay / 2, Stuff.AIR);
        return t;
    }
    /** Posts and floors of concrete, a skin of brick with windows between them. */
    static Town frame(int storeys, int long_, int deep) {
        Town t = new Town();
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            t.box(0, y, 0, deep - 1, y + 2, long_ - 1, Stuffs.BRICK).box(1, y, 1, deep - 2, y + 2, long_ - 2, Stuff.AIR);
            for (int z = 2; z < long_ - 2; z += 5) for (int x : new int[]{0, deep - 1}) t.box(x, y + 1, z, x, y + 1, z + 1, Stuffs.GLASS);
            for (int z = 0; z < long_; z += 5) for (int x : new int[]{0, (deep - 1) / 2, deep - 1}) t.box(x, y, z, x, y + 2, z, Stuffs.CONCRETE);
            t.box(0, y + 3, 0, deep - 1, y + 3, long_ - 1, Stuffs.CONCRETE);
        }
        return t;
    }
    /** One room or two, one storey. */
    static Town cabin(Stuff wall, Stuff roof) {
        Town t = new Town().box(0, 0, 0, 10, 2, 7, wall).box(1, 0, 1, 9, 2, 6, Stuff.AIR).box(5, 0, 1, 5, 2, 6, wall).box(5, 0, 3, 5, 1, 3, Stuff.AIR).box(0, 3, 0, 10, 3, 7, roof);
        for (int x : new int[]{2, 8}) for (int z : new int[]{0, 7}) t.set(x, 1, z, Stuffs.GLASS);
        return t.box(0, 0, 3, 0, 1, 3, Stuff.AIR);
    }
    private static Kind[] kinds;
    static synchronized Kind[] kinds() {
        if (kinds != null) return kinds;
        List<Kind> l = new ArrayList<>();
        l.add(kind("nine storeys of panels", flats(9, 36, 13, 6, Stuffs.CONCRETE, Stuffs.CONCRETE)));
        l.add(kind("nine storeys on posts", frame(9, 36, 13)));
        l.add(kind("five storeys of brick", flats(5, 36, 13, 9, Stuffs.BRICK, Stuffs.CONCRETE)));
        for (Object[] o : Home.OF) for (int way = 0; way < 2; way++) {
            Town t = (Town) o[1], u = new Town();
            for (int[] b : Trial.blocks(t)) if (way == 0) u.set(b[0], b[1], b[2], t.at(b[0], b[1], b[2])); else u.set(b[2], b[1], 16 - b[0], t.at(b[0], b[1], b[2]));
            l.add(kind(o[0] + (way == 0 ? "" : " turned"), u));
        }
        l.add(kind("cabin of boards", cabin(Stuffs.BOARDS, Stuffs.BOARDS)));
        return kinds = l.toArray(new Kind[0]);
    }

}
