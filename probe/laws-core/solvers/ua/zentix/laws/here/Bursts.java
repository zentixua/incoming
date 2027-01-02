package ua.zentix.laws.here;

import ua.zentix.destruction.law.*;
import ua.zentix.laws.core.*;
import ua.zentix.laws.here.Mails.*;

import java.util.*;

/** A charge: the front runs once over the land as it stands at that tick, and each building in its reach gets its whole blow at the moment the front first comes to it. */
final class Bursts {
    private Bursts() {}

    /** A gift's front comes by its own curve. What the laws set off themselves comes no quicker than anything else of theirs. */
    static long ticks(Burst b, double r) { return Math.max(b.given() ? 1 : (long) Math.ceil(r / 20), Math.max(1, (long) Math.ceil(Front.arrives(b.kg(), r) * 20))); }

    static void goesOff(Step s, Burst b) {
        int x = At.x(b.at()), y = At.y(b.at()), z = At.z(b.at()), reach = Front.reach(b.kg()) + 1;
        Set<Long> chunks = new TreeSet<>();
        for (int cx = x - reach >> 4; cx <= x + reach >> 4; cx++) for (int cz = z - reach >> 4; cz <= z + reach >> 4; cz++) chunks.add(At.chunk(cx, cz));
        s.read(chunks);
        List<List<Long>> buildings = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        int high = 0;
        for (long c : chunks) { short[] of = s.blocks(c); high = Math.max(high, of.length >> 8); for (int i = 0; i < of.length; i++) if (of[i] != Matter.AIR) { long at = At.of((At.cx(c) << 4) + (i & 15), i >> 8, (At.cz(c) << 4) + (i >> 4 & 15)); if (near(b, at, reach) && !seen.contains(at)) { List<Long> l = Buildings.hangsTogether(s, List.of(at)); seen.addAll(l); buildings.add(l); } } }
        Front front = front(s, b, high);
        for (List<Long> l : buildings) blow(s, b, front, l, reach);
        long j = Math.round(b.kg() * Matter.TNT * 100);
        if (b.given()) s.move(b.deed(), Holder.GIVEN, Holder.SKY, Holder.KG, Math.round(b.kg() * 1e6));
        s.move(b.deed(), b.given() ? Holder.GIVEN : Holder.FUEL, Holder.SKY, Holder.J, j);
    }

    private static boolean near(Burst b, long at, int reach) { long x = At.x(at) - At.x(b.at()), y = At.y(at) - At.y(b.at()), z = At.z(at) - At.z(b.at()); return x * x + y * y + z * z <= (long) reach * reach; }

    /** What may not be harmed is solid from the start: the front is asked what it takes with nobody refusing, the guards about that, and once more with what they keep, till nobody has anything new to say. */
    private static Front front(Step s, Burst b, int high) {
        Set<Long> firm = new HashSet<>(), asked = new HashSet<>();
        int cx = At.x(b.at()), cz = At.z(b.at());
        Map<Long, Integer> tops = new HashMap<>();
        while (true) {
            List<Long> takes = new ArrayList<>();
            Front f = new Front(new Front.Land() {
                public Stuff at(int x, int y, int z) { return y < 0 ? Matter.GROUND : firm.contains(At.of(x, y, z)) ? Matter.FIRM : Matter.STUFF[s.at(x, y, z)]; }
                public int top(int x, int z) { return tops.computeIfAbsent(At.of(x, 0, z), k -> { int y = high - 1; while (y >= 0 && s.at(x, y, z) == Matter.AIR) y--; return y; }); }
                public int low() { return -4; }
                public int high() { return high; }
            }, cx, At.y(b.at()), cz, b.kg(), (x, y, z) -> { if (y >= 0) takes.add(At.of(x, y, z)); });
            boolean more = asked.addAll(takes);
            if (!more) return f;
            Set<Long> keeps = s.kept(List.of(b.deed()), takes);
            if (!firm.addAll(keeps)) return f;
        }
    }

    private static void blow(Step s, Burst b, Front front, List<Long> blocks, int reach) {
        List<Object[]> l = new ArrayList<>();
        double first = Double.MAX_VALUE, fastest = 0;
        for (long at : blocks) if (near(b, at, reach)) {
            double has = 0;
            for (int k = 0; k < 6; k++) {
                int x = At.x(at), y = At.y(at), z = At.z(at), ny = y + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (ny < 0 || Matter.STUFF[s.at(x + (k == 0 ? 1 : k == 1 ? -1 : 0), ny, z + (k == 4 ? 1 : k == 5 ? -1 : 0))].solid()) continue;
                Front.Brings g = front.brings(x, y, z, k);
                if (g == null) continue;
                l.add(new Object[]{at, (byte) k, (float) g.peak(), (float) g.push()});
                first = Math.min(first, g.after());
                has += g.push();
            }
            fastest = Math.max(fastest, has / Math.max(1, Matter.STUFF[s.at(at)].mass()) / 20);
        }
        if (l.isEmpty()) return;
        int n = l.size();
        long[] at = new long[n]; byte[] face = new byte[n]; float[] peak = new float[n], push = new float[n];
        double near = Double.MAX_VALUE;
        for (int k = 0; k < n; k++) { at[k] = (long) l.get(k)[0]; face[k] = (byte) l.get(k)[1]; peak[k] = (float) l.get(k)[2]; push[k] = (float) l.get(k)[3]; near = Math.min(near, Math.sqrt(Math.pow(At.x(at[k]) - At.x(b.at()), 2) + Math.pow(At.y(at[k]) - At.y(b.at()), 2) + Math.pow(At.z(at[k]) - At.z(b.at()), 2))); }
        s.send(ticks(b, near), new Blow(b.deed(), at, face, peak, push, Math.min(Here.FASTEST, fastest)));
    }
}
