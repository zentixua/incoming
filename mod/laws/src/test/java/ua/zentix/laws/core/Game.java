package ua.zentix.laws.core;


import java.io.*;
import java.util.*;

/** The made-up game: blocks by chunk, items, a player who changes blocks, claims, chunks in memory and on the disk, a clock. All of it on one thread. */
final class Game implements Writer.Game {
    /** How the world behaves: ticks a guard or the disk may take, how often it saves, in what order it tells what happens in one tick; whether all land in memory is handed over with the first event. Below nought: both answer between ticks too. */
    record Ways(long seed, int guards, int disk, double saves, double records, int writes, boolean first) {
        static final Ways PLAIN = new Ways(0, 0, 0, 0, 0, 1 << 30, false);
    }
    private static final class Chunk { long[] of = new long[256 * (Scene.HIGH + 1)]; { Arrays.fill(of, 0, 256, ua.zentix.laws.plain.PlainFacts.SOIL); } final List<Long> items = new ArrayList<>(); long saved, lain; boolean here; }

    final Scene scene;
    final Ways ways;
    final Drive drive;
    final Laws laws;
    Journal journal;
    Engine engine;
    private Map<Long, Chunk> chunks = new TreeMap<>();
    private final Map<Object, Long> ready = new HashMap<>();
    private Random chance;
    private long times;
    private int skip;
    /** When the engine last did anything: it has stuck if that is long ago, by ticks and by the clock. */
    private long did = -1, when, still;
    /** All that was written, by its key: each block with its tick. */
    final TreeMap<String, String> history = new TreeMap<>();
    /** The sum of what was not nought in any look at the books; the land CONTROL leaves out of the log. */
    long off;
    long audits;
    boolean forgets;

    Game(Scene scene, Ways ways, Laws laws, Engine engine, Drive drive) {
        this.scene = scene; this.ways = ways; this.laws = laws; this.drive = drive;
        for (long c : scene.chunks) { Chunk k = new Chunk(); chunks.put(c, k); k.here = !scene.away.contains(c); }
        scene.blocks.forEach((at, v) -> chunks.get(At.chunk(at)).of[in(at)] = v);
        for (var e : chunks.entrySet()) drive.replace(file(e.getKey()), bytes(e.getValue()));
        start = mass();
        begin(engine);
    }
    /** What there was, and what the game has made since of land that nobody had made. */
    long start;
    /** What the game makes late is not flat: so many layers of soil over the ground. */
    int hills;

    private void begin(Engine e) {
        engine = e;
        journal = new Journal(drive, laws, e);
        journal.bare = forgets;
        chance = new Random(ways.seed + 7919 * e.world());
        skip = journal.open();
    }

    /** The power came back. */
    void again(Engine e) {
        ready.clear();
        told.clear();
        falling.clear();
        begin(e);
        for (var c : chunks.entrySet()) {
            Chunk k = chunk(drive.read(file(c.getKey())));
            Unsaved.Forward f = journal.unsaved.forward(c.getKey(), k.saved);
            if (f == null && journal.unsaved.concerns(c.getKey())) throw new IllegalStateException("a copy nobody knows");
            things(drive.read(things(c.getKey())), k);
            List<Unsaved.Op> dropped = journal.unsaved.dropped(c.getKey(), k.lain);
            if (dropped == null && journal.unsaved.lies(c.getKey())) throw new IllegalStateException("things nobody knows");
            Chunk disk = k;
            if (f != null && f.whole() != null) k = chunk(f.whole().bytes());
            if (k != disk) { k.items.addAll(disk.items); k.saved = disk.saved; k.lain = disk.lain; }
            if (f != null) for (Unsaved.Op o : f.ops()) k.of[in(o.at())] = value(o.value());
            if (dropped != null) for (Unsaved.Op o : dropped) k.items.add(o.bits() ? inside(o.value()) : value(o.value()));
            k.here = !scene.away.contains(c.getKey()) || e.present(c.getKey(), e.world() + 1);
            c.setValue(k);
        }
    }

    private static int in(long at) { return At.x(at) & 15 | (At.z(at) & 15) << 4 | At.y(at) + 1 << 8; }
    /** A chest has its number in what it holds. */
    private static Held held(long v) { return v >> 16 == 0 ? new Held((int) v, null) : new Held((int) (v & 0xFFFF), new byte[]{(byte) (v >> 24), (byte) (v >> 16)}); }
    private static int code(long v) { return (int) (v & 0xFFFF); }
    private static long value(Held h) { return h.code() | (h.holds() == null ? 0 : (long) (h.holds()[0] << 8 | h.holds()[1] & 255) << 16); }
    private static String file(long c) { return "chunk " + c; }
    /** Runs of the same, so that saving costs the trial nothing. */
    private static byte[] bytes(Chunk c) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(b)) {
            o.writeLong(c.saved);
            for (int k = 0, n; k < c.of.length; k = n) { for (n = k; n < c.of.length && c.of[n] == c.of[k]; ) n++; o.writeShort(n - k); o.writeLong(c.of[k]); }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return b.toByteArray();
    }
    /** What lies about is saved apart from the blocks, as the game does: a cut can come between the two. */
    private static String things(long c) { return "things " + c; }
    private static byte[] things(Chunk c) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(b)) {
            o.writeLong(c.lain);
            o.writeInt(c.items.size());
            for (long v : c.items) o.writeLong(v);
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return b.toByteArray();
    }
    private static void things(byte[] b, Chunk to) {
        if (b == null) return;
        try (DataInputStream i = new DataInputStream(new ByteArrayInputStream(b))) {
            to.lain = i.readLong();
            for (int n = i.readInt(); n > 0; n--) to.items.add(i.readLong());
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    private static Chunk chunk(byte[] b) {
        Chunk c = new Chunk();
        try (DataInputStream i = new DataInputStream(new ByteArrayInputStream(b))) {
            c.saved = i.readLong();
            for (int k = 0; k < c.of.length; ) { int n = i.readShort(); long v = i.readLong(); Arrays.fill(c.of, k, k += n, v); }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return c;
    }

    // ---- a tick ----

    /** What happens in this tick of itself, in an order drawn anew for each way of running, the same after a stop. */
    private List<Runnable> script(long t) {
        List<Runnable> l = new ArrayList<>();
        for (Scene.Give g : scene.gives) if (g.tick() == t) l.add(() -> hear(new Line.Give(g.in(), g.mail())));
        for (Scene.Change c : scene.changes) if (c.tick() == t) l.add(() -> { Chunk k = chunks.get(At.chunk(c.at())); hear(new Line.Set(c.at(), code(k.of[in(c.at())]), held(c.to()), k.saved)); set.put(c, laws.mg(c.to()) - laws.mg(code(k.of[in(c.at())]))); k.of[in(c.at())] = c.to(); });
        if (t == 1) for (var c : chunks.entrySet()) if (!scene.away.contains(c.getKey())) l.add(() -> hear(new Line.Present(c.getKey(), true)));
        if (t == scene.back) for (long c : scene.away) if (chunks.containsKey(c)) l.add(() -> { hear(new Line.Present(c, true)); chunks.get(c).here = true; });
        Collections.shuffle(l, new Random(ways.seed * 31 + t));
        return l;
    }
    private void hear(Line l) { journal.hear(l); }
    private void note(Line.Wrote w) { long at = w.key().at(); String k = w.key().tick() + " " + (At.x(at) - scene.dx) + " " + At.y(at) + " " + (At.z(at) - scene.dz) + " " + w.key().what() + (w.key().what() == Write.What.DROP || w.key().what() == Write.What.BITS && w.key().piece().at() != at ? " " + w.key().piece().tick() + " " + (At.x(w.key().piece().at()) - scene.dx) + " " + At.y(w.key().piece().at()) + " " + (At.z(w.key().piece().at()) - scene.dz) : ""), v = w.how() + " " + value(w.value()), was = history.put(k, v); if (was != null && !was.equals(v)) throw new IllegalStateException(k + " was " + was + " and is " + v); }

    void tick() {
        long t = engine.world() + 1;
        if (did != engine.steps + engine.vain) { did = engine.steps + engine.vain; when = System.nanoTime(); still = 0; }
        if (++still > 20_000 && System.nanoTime() - when > 30_000_000_000L) throw new IllegalStateException("it never ends: " + engine.doing());
        List<Runnable> s = script(t);
        for (Runnable r : s.subList(Math.min(skip, s.size()), s.size())) r.run();
        skip = 0;
        if (t == scene.gives.stream().mapToLong(Scene.Give::tick).min().orElse(0) && ways.first) for (var c : chunks.entrySet()) if (c.getValue().here) land(c.getKey());
        serve();
        // in the end the game makes what land it never had, where something is owed to it
        if (t >= scene.back) for (long c : engine.owed()) if (!loaded(c)) { if (!chunks.containsKey(c)) { Chunk k = new Chunk(); Arrays.fill(k.of, 256, 256 * (1 + hills), ua.zentix.laws.plain.PlainFacts.SOIL); start += 256L * (1 + hills) * laws.mg(ua.zentix.laws.plain.PlainFacts.SOIL); drive.replace(file(c), bytes(k)); chunks.put(c, k); } hear(new Line.Present(c, true)); chunks.get(c).here = true; }
        write();
        if (falls) falls();
        if (flyer != null) flyer.run();
        for (var c : chunks.entrySet()) if (c.getValue().here && (journal.unsaved.concerns(c.getKey()) || journal.unsaved.lies(c.getKey())) && chance.nextDouble() < ways.saves) save(c.getKey());
        if (chance.nextDouble() < ways.records) { audit(); journal.record(); journal.sure(); }
        else if (chance.nextDouble() < ways.records) journal.sure();
        if (voice != null) voice.tick();
        journal.tick();
    }

    /** Who speaks the language here, if anybody does. */
    ua.zentix.laws.said.Voice voice;
    @Override public void did(Write w, Held v) { if (voice != null) voice.did(w, v); }

    long writes;
    void write() { long z = System.nanoTime(); try { write0(); } finally { writes += System.nanoTime() - z; } }
    private void write0() { for (Line.Wrote w : Writer.write(journal, this, new java.util.function.BooleanSupplier() { int left = ways.writes; @Override public boolean getAsBoolean() { return left-- > 0; } })) note(w); }

    /** What steps wait for, each after its own while. */
    boolean serve() {
        boolean any = false;
        long now = engine.world();
        for (long c : engine.wanted()) if (ready.computeIfAbsent(c, k -> now + chance.nextInt(Math.max(1, ways.disk + 1))) <= now) {
            ready.remove(c);
            any = true;
            land(c);
        }
        for (var a : engine.asked()) if (ready.computeIfAbsent(a, k -> now + chance.nextInt(Math.max(1, ways.guards + 1))) <= now) { ready.remove(a); any = true; hear(new Line.Answer(a.deed(), a.at(), a.lays(), loaded(At.chunk(a.at())) && (scene.keeps(a.at()) || voice != null && voice.keeps(a)))); }
        return any;
    }

    private void land(long c) {
        Chunk k = chunks.get(c);
        if (k == null) { hear(new Line.Land(c, 0, null, null)); return; }
        byte[] b = k.here ? bytes(k) : drive.read(file(c));
        if (!k.here) k = chunk(b);
        int[][] of = new int[3][];
        for (int i = 0; i < k.of.length; i++) if (code(k.of[i]) != 0) { int y = (i >> 8) - 1; if (of[(y >> 4) + 1] == null) of[(y >> 4) + 1] = new int[4096]; of[(y >> 4) + 1][i & 255 | (y & 15) << 8] = code(k.of[i]); }
        hear(new Line.Land(c, k.saved, () -> b, new Sections(-1, of)));
    }

    void save(long c) {
        Chunk k = chunks.get(c);
        long time = ++times;
        journal.saving(c, time, false);
        journal.sure();
        k.saved = time;
        drive.replace(file(c), bytes(k));
        journal.unsaved.saved(c, time, false);
        if (told.add(c)) hear(new Line.Saving(c, k.lain, true));
        long lain = ++times;
        journal.saving(c, lain, true);
        journal.sure();
        k.lain = lain;
        drive.replace(things(c), things(k));
        journal.unsaved.saved(c, lain, true);
    }

    void stop() { for (var c : chunks.entrySet()) if (c.getValue().here) save(c.getKey()); audit(); journal.record(); journal.close(); }
    /** What happened, in int: how much came loose, was laid, lies as items; stores that went off; what burnt. */
    String lived() {
        int[] n = new int[6];
        history.forEach((k, v) -> { boolean store = code(Long.parseLong(v.substring(v.indexOf(' ') + 1))) == ua.zentix.laws.plain.PlainFacts.STORE; n[k.endsWith("TAKE") ? 0 : k.endsWith("LAY") ? 1 : k.contains("DROP") ? 2 : store ? 3 : 4]++; if (!v.startsWith("DONE")) n[5]++; });
        return n[0] + " came loose, " + n[1] + " laid, " + n[2] + " items, " + n[3] + " stores went off, " + n[4] + " burnt, " + n[5] + " not as meant";
    }
    void audit() { audits++; for (long v : engine.audit()) off += Math.abs(v); }
    boolean over() { return engine.world() >= scene.until && engine.world() > scene.back && engine.idle(); }

    // ---- the writer's side ----

    /** All changes are told here. */
    private final Set<Long> told = new HashSet<>();
    @Override public boolean loaded(long c) {
        Chunk k = chunks.get(c);
        if (k == null || !k.here) return false;
        // which copy of what lies about is the one on the disk has to be known before anything of ours drops there
        if (told.add(c)) hear(new Line.Saving(c, k.lain, true));
        return true;
    }
    @Override public boolean keeps(long deed, long at, boolean lays) { Laws.Ask a = new Laws.Ask(deed, at, lays); return scene.keeps(at) || voice != null && engine.answer(a) == null && voice.keeps(a); }
    @Override public long saved(long c) { return chunks.get(c).saved; }
    @Override public Held at(long at) { Chunk k = chunks.get(At.chunk(at)); return k == null ? Held.NOTHING : held(k.of[in(at)]); }
    @Override public void set(long at, Held v) { chunks.get(At.chunk(at)).of[in(at)] = value(v); }
    @Override public void bits(long at, Held v) { if (v.holds() != null) chunks.get(At.chunk(at)).items.add(inside(v)); }
    /** What was in a thing that broke to bits: it weighs nothing, as it is no block. */
    private static long inside(Held v) { return value(v) & ~0xFFFFL; }
    @Override public void item(long at, Held v) { chunks.get(At.chunk(at)).items.add(value(v)); }

    // ---- falls flown by the game ----

    /** Whether it flies what the engine lets go: each after a while of its own straight down, on what stands there then, which it strikes; some break to bits, some are left as items. What it has in the air is in no save: after a cut it asks anew. */
    boolean falls;
    /** Who flies it in place of that, asked once a tick; and whether a block may leave its place yet. */
    Runnable flyer;
    java.util.function.Predicate<Write> leaves;
    @Override public boolean ready(Write w) { return leaves == null || leaves.test(w); }
    /** What stands or lies there in the game, 0 for nothing; land no chunk was made for is soil up to 0. */
    int code(int x, int y, int z) { Chunk c = chunks.get(At.chunk(x >> 4, z >> 4)); return c == null ? y < 0 ? ua.zentix.laws.plain.PlainFacts.SOIL : 0 : y < -1 ? ua.zentix.laws.plain.PlainFacts.SOIL : y >= Scene.HIGH ? 0 : code(c.of[(x & 15) | (z & 15) << 4 | y + 1 << 8]); }
    int struck;
    private final Map<Write.Piece, Long> falling = new TreeMap<>();
    private void falls() {
        long now = engine.world();
        // whoever flies it after a start asks whose doing it is, and a deed the engine does not name is forgotten at the start
        for (Loose l : engine.aloft()) if (!engine.deeds().contains(l.deed())) throw new IllegalStateException("in the air and nobody's: " + l);
        for (Loose l : engine.aloft()) {
            int h = l.piece().hashCode() * 0x9E3779B9 >>> 8;
            if (falling.computeIfAbsent(l.piece(), p -> now + 3 + h % 20) > now) continue;
            falling.remove(l.piece());
            int x = At.x(l.piece().at()), y = At.y(l.piece().at()), z = At.z(l.piece().at());
            Chunk c = chunks.get(At.chunk(l.piece().at()));
            while (y > 0 && (c == null || code(c.of[in(At.of(x, y - 1, z))]) == 0)) y--;
            if (y > 0 && y < At.y(l.piece().at())) { struck++; hear(new Line.Give(0, ua.zentix.laws.run.Run.knock(l.deed(), At.of(x, y - 1, z), 2, 1e9, l.mg() / 1e6 * 5, 5))); }
            long at = At.of(x, y, z);
            hear(new Line.Give(0, h % 5 == 0 ? ua.zentix.laws.run.Run.shattered(l, at) : h % 7 == 0 ? ua.zentix.laws.run.Run.dropped(l, at) : ua.zentix.laws.run.Run.landed(l, at)));
        }
    }

    // ---- at the end ----

    /** All that stands and lies there, moved back by where the scene was put. */
    String end() {
        List<String> l = new ArrayList<>();
        for (var c : chunks.entrySet()) {
            for (int i = 0; i < c.getValue().of.length; i++) if (c.getValue().of[i] != 0 && i >> 8 > 0) l.add((((At.cx(c.getKey()) << 4) + (i & 15)) - scene.dx) + " " + ((i >> 8) - 1) + " " + ((At.cz(c.getKey()) << 4) + (i >> 4 & 15) - scene.dz) + " " + c.getValue().of[i]);
        }
        List<Long> items = new ArrayList<>();
        for (Chunk c : chunks.values()) items.addAll(c.items);
        Collections.sort(l);
        Collections.sort(items);
        return String.join("\n", l) + "\nitems " + items;
    }
    // ---- a player's hands ----

    int hands;
    private final List<Long> pockets = new ArrayList<>();
    private long placed;
    /** Takes some block that stands in the game now, or sets one where there is none. */
    void player(Random r) {
        List<Long> at = scene.blocks.keySet().stream().sorted().toList();
        for (int k = r.nextInt(4); k > 0; k--) {
            long p = at.get(r.nextInt(at.size()));
            Chunk c = chunks.get(At.chunk(p));
            if (!c.here || scene.keeps(p)) continue;
            long was = c.of[in(p)], now = was == 0 ? ua.zentix.laws.plain.PlainFacts.BRICK : 0;
            hear(new Line.Set(p, code(was), held(now), c.saved));
            c.of[in(p)] = now;
            hands++;
            if (was == 0) placed += laws.mg(code(now)); else pockets.add(was);
        }
    }
    /** All blocks, items and pockets less what was placed, mg. */
    long mass() {
        long m = -placed;
        for (Chunk c : chunks.values()) { for (long v : c.of) m += laws.mg(code(v)); for (long v : c.items) m += laws.mg(code(v)); }
        for (long v : pockets) m += laws.mg(code(v));
        return m;
    }
    private final Map<Scene.Change, Long> set = new HashMap<>();
    /** The books against what is counted without them: the game's blocks and items, what the scene gave, the stores that are gone. Null: they agree. */
    String count() {
        Books b = engine.books;
        long items = 0, given = 0, stores = 0;
        for (Chunk c : chunks.values()) for (long v : c.items) items += laws.mg(code(v));
        for (Scene.Give g : scene.gives) given += Math.round(g.kg() * 1e6);
        for (var e : history.entrySet()) if (e.getKey().endsWith("CLEAR") && code(Long.parseLong(e.getValue().substring(e.getValue().indexOf(' ') + 1))) == ua.zentix.laws.plain.PlainFacts.STORE) stores++;
        long sky = b.has(Holder.SKY, Holder.KG), gone = start - mass() + set.values().stream().mapToLong(v -> v).sum();
        if (b.has(Holder.ITEMS, Holder.KG) != items) return "items: " + items + " there, in the books " + b.has(Holder.ITEMS, Holder.KG);
        if (b.has(Holder.GIVEN, Holder.KG) != -given) return "given " + given + ", in the books " + b.has(Holder.GIVEN, Holder.KG);
        if (Math.abs(b.has(Holder.GIVEN, Holder.J) + given * 460) > 460L * scene.gives.size()) return "J given " + given * 460 + ", in the books " + b.has(Holder.GIVEN, Holder.J);
        if (gone != sky + b.has(Holder.GIVEN, Holder.KG) + b.has(Holder.WHOLE, Holder.KG) + b.has(Holder.GROUND, Holder.KG)) return "mg gone from the game " + gone + ", in the books " + (sky - given + b.has(Holder.WHOLE, Holder.KG));
        // what burnt is what went up and was neither given nor a store; 15 MJ a kilogram, a store 5 kg at 4.6
        if (hands == 0) { long up = sky - given - stores * laws.mg(ua.zentix.laws.plain.PlainFacts.STORE); if (Math.abs(-b.has(Holder.FUEL, Holder.J) - up * 1500 - stores * 2_300_000_000L) > 5000) return "J of fuel " + (up * 1500 + stores * 2_300_000_000L) + ", in the books " + -b.has(Holder.FUEL, Holder.J); }
        return null;
    }
    /** Blocks that stood in a claim and do not. */
    int missing() { int n = 0; for (var e : scene.blocks.entrySet()) if (e.getValue() != 0 && scene.keeps(e.getKey()) && chunks.get(At.chunk(e.getKey())).of[in(e.getKey())] != e.getValue()) n++; return n; }

    /** Chests that are lost or there twice. */
    int[] chests() {
        int[] n = new int[scene.chests + 1];
        for (Chunk c : chunks.values()) { for (long v : c.of) if (v >> 16 > 0) n[(int) (v >> 16)]++; for (long v : c.items) if (v >> 16 > 0) n[(int) (v >> 16)]++; }
        for (long v : pockets) if (v >> 16 > 0) n[(int) (v >> 16)]++;
        int lost = 0, twice = 0;
        for (int k = 1; k < n.length; k++) { if (n[k] == 0) lost++; if (n[k] > 1) twice++; }
        return new int[]{lost, twice};
    }
}
