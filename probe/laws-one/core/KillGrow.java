import java.util.*;

/**
 * Kill, but the event comes to ever new land after its record was written (by the engineer of the seventh round). Land read from the disk when played again is no longer as it was first handed over.
 * A cut of the power. The engine writes one record of itself, whole, at one tick; after it a log: what came in, and what it wrote into blocks. The log is made durable before any chunk that holds such a write is saved.
 * The game saves its chunks when it likes. Started again, the engine takes the record, plays the log's inputs again (the end follows from the inputs alone) and so knows what should stand in the land it works on;
 * a chunk that is older is brought there, one that is not older already is.
 * Chests fly between chunks by a law, players put in and take out. Asked, over many kills: is any chest lost or had twice. Controls: chunks saved before the log; each chunk's part of the engine saved with the chunk.
 */
public final class KillGrow {
    static final int CHUNKS = 40, SLOTS = 8;
    static long mix(long v) { v ^= v >>> 31; v *= 0x9E3779B97F4A7C15L; return v ^ v >>> 29; }

    /** The engine: chests in flight, each with where and when it comes down. Everything follows from the inputs. */
    static final class Engine {
        int tick;
        /** The event's land grows: so many chunks it works on by now. */
        static int land(int t) { return Math.min(CHUNKS, 4 + t / 4); }
        final TreeMap<Integer, int[]> aloft = new TreeMap<>();       // chest -> {chunk, slot, tick of landing}
        Engine copy() { Engine e = new Engine(); e.tick = tick; aloft.forEach((k, v) -> e.aloft.put(k, v.clone())); return e; }
        /** One tick over the blocks as they are for the engine; what it writes goes to {@code out}: chunk, slot, what stood, what stands. */
        void step(int[][] at, List<int[]> out) {
            tick++;
            for (var e : new ArrayList<>(aloft.entrySet())) if (e.getValue()[2] <= tick) {
                int c = e.getValue()[0], s = e.getValue()[1];
                while (at[c][s] != 0) { s++; if (s == SLOTS) { s = 0; c = (c + 1) % land(tick); } }
                at[c][s] = e.getKey();
                out.add(new int[]{c, s, 0, e.getKey()});
                aloft.remove(e.getKey());
            }
            for (int c = 0; c < land(tick); c++) { long h = mix(tick * 1000L + c); int s = (int) (h & 7); if ((h >>> 8 & 7) != 0 || at[c][s] == 0) continue;
                int id = at[c][s]; at[c][s] = 0; out.add(new int[]{c, s, id, 0});
                aloft.put(id, new int[]{(int) ((h >>> 16 & 0xFFFF) % land(tick)), (int) (h >>> 40 & 7), tick + 1 + (int) (h >>> 50 & 15)}); }
        }
    }
    static int[][] copy(int[][] a) { int[][] b = new int[a.length][]; for (int i = 0; i < a.length; i++) b[i] = a[i].clone(); return b; }

    /** Returns chests lost and chests had twice after one kill. way 0: as designed; 1: chunks saved before the log; 2: no log, what flies from a chunk is saved with that chunk. */
    static int[] once(long seed, int way) {
        Random r = new Random(seed);
        int[][] world = new int[CHUNKS][SLOTS];
        int id = 0;
        for (int c = 0; c < CHUNKS; c++) for (int s = 0; s < 4; s++) world[c][s] = ++id;
        int all = id; int[][] first = copy(world);
        Engine e = new Engine();
        // what is on the disk
        int[][] disk = copy(world);
        Engine record = e.copy();
        int[][] recordBlocks = copy(world);
        List<int[]> log = new ArrayList<>(), durable = new ArrayList<>();      // inputs: tick, chunk, slot, was, now
        List<Map<Integer, int[]>> with = new ArrayList<>();
        for (int c = 0; c < CHUNKS; c++) with.add(new TreeMap<>());
        int end = 50 + r.nextInt(150), sure = 0;             // sure: the tick to which the durable log speaks
        int[] savedAt = new int[CHUNKS];
        for (int t = 0; t < end; t++) {
            // a player moves a chest by hand: an input with its tick
            if (r.nextInt(3) == 0) { int c = r.nextInt(Engine.land(t)), s = r.nextInt(SLOTS), d = r.nextInt(Engine.land(t)), q = r.nextInt(SLOTS);
                if (world[c][s] != 0 && world[d][q] == 0 && (c != d || s != q)) { log.add(new int[]{t, c, s, d, q}); world[d][q] = world[c][s]; world[c][s] = 0; } }
            e.step(world, new ArrayList<>());
            for (int k = 0; k < 3; k++) if (r.nextInt(4) == 0) { int c = r.nextInt(CHUNKS); if (way < 2) { durable = new ArrayList<>(log); sure = t + 1; } disk[c] = world[c].clone(); savedAt[c] = t + 1;
                Map<Integer, int[]> m = new TreeMap<>(); if (way == 2) for (var a : e.aloft.entrySet()) if (a.getValue()[0] == c) m.put(a.getKey(), a.getValue().clone()); with.set(c, m); }
            if (r.nextInt(40) == 0) { record = e.copy(); recordBlocks = copy(world); log.clear(); durable = new ArrayList<>(); sure = t + 1; }
            if (r.nextInt(10) == 0) { durable = new ArrayList<>(log); sure = t + 1; }
        }
        // the power goes. Started again:
        int[][] now = copy(disk);
        Collection<Integer> flying;
        if (way < 2) {
            Engine f = record.copy();
            int[][] should = copy(recordBlocks); for (int c = Engine.land(f.tick); c < CHUNKS; c++) if (way == 0) should[c] = disk[c].clone(); else should[c] = first[c].clone();
            int to = Math.max(f.tick, sure);
            int n = 0;
            while (f.tick < to) { while (n < durable.size() && durable.get(n)[0] == f.tick) { int[] i = durable.get(n++); if (should[i[1]][i[2]] != 0 && should[i[3]][i[4]] == 0) { should[i[3]][i[4]] = should[i[1]][i[2]]; should[i[1]][i[2]] = 0; } } f.step(should, new ArrayList<>()); }
            // the record carries the blocks of the land it works on: a chunk that is older is brought to what should stand; one that is newer than the log can only be left
            now = should;
            for (int c = 0; c < CHUNKS; c++) if (savedAt[c] > to) now[c] = disk[c].clone();
            flying = f.aloft.keySet();
        } else { Set<Integer> s = new TreeSet<>(); List<Integer> l = new ArrayList<>(); for (Map<Integer, int[]> m : with) l.addAll(m.keySet()); flying = l; }
        int[] many = new int[all + 1];
        for (int[] c : now) for (int v : c) many[v]++;
        for (int v : flying) many[v]++;
        int lost = 0, twice = 0;
        for (int v = 1; v <= all; v++) { if (many[v] == 0) lost++; if (many[v] > 1) twice++; }
        return new int[]{lost, twice};
    }
    public static void main(String[] a) {
        String[] name = {"record holds only land worked on; land reached later read from disk", "same, but blocks as first reached are in the log", "CONTROL, each chunk saves its own part"};
        for (int way = 0; way < 3; way++) { int lost = 0, twice = 0, bad = 0; for (int k = 0; k < 2000; k++) { int[] o = once(k, way); lost += o[0]; twice += o[1]; if (o[0] + o[1] > 0) bad++; }
            System.out.printf("%s: 2000 kills, %d with a fault; chests lost %d, had twice %d%n", name[way], bad, lost, twice); }
    }
}
