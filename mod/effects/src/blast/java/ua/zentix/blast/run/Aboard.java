package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cores;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.blast.BlastMod;
import ua.zentix.blast.law.Blast;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Ruin;
import ua.zentix.destruction.law.Stance;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Together;

/**
 * Craft under one burst by the law of several lands ({@link Together}): each in its own axes, one air with the world's round them, the world's walls standing. It is worked beside the ticks; what is known by a tick goes in it, so a hull
 * comes apart as the gas takes it. By then its mod may have made several craft of it, each in a plot of its own: they are followed.
 */
final class Aboard {
    /** kg: above it today's way answers. At 200 a hull of 500 blocks took 2 to 5 s of a worker, at 2400 77 s and 840 MB (4 cores). */
    static final double MOST = 500;

    /** As it was at the burst. {@code gone}: what has left it before front and gas come: knocked out by the body, cut by touch. {@code at}: the block of its frame the charge is in. */
    record Hull(Body body, UUID id, BlockWindow window, BoundingBox box, Craft.Pose pose, List<BlockPos> gone, BlockPos at) {
        /** Whether the law would be asked the same of it: the same blocks, the charge in the same place among them. How it lies in the world has little to say. */
        boolean same(Hull o) {
            if (!id.equals(o.id) || !at.equals(o.at) || !box.equals(o.box) || !new HashSet<>(gone).equals(new HashSet<>(o.gone))) return false;
            for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) if (window.at(p.getX(), p.getY(), p.getZ()) != o.window.at(p.getX(), p.getY(), p.getZ())) return false;
            return true;
        }
    }

    /** A block that goes, s after the burst, and how fast, m/s in the craft's frame. */
    private record Lost(BlockPos at, double when, Vec3 speed) {}

    /** What the law has come to: blocks lost of each craft, by time; what each block has passed on. */
    private record Known(List<List<Lost>> lost, List<float[]> pressed, boolean over) {}

    /** What has become of a craft: itself, and what has split off it. Its blocks lie as they did, by {@code away} from where they were. */
    private static final class Part {
        final Body body;
        final UUID id;
        final BlockWindow window;
        final BlockPos away;
        Craft.Pose pose;

        Part(Body body, UUID id, BlockWindow window, BlockPos away, Craft.Pose pose) {
            this.body = body;
            this.id = id;
            this.window = window;
            this.away = away;
            this.pose = pose;
        }
    }

    private static final class One {
        /** Replaced once, if it is asked anew when the burst has come ({@link #again}). */
        volatile Hull hull;
        /** Replaced once, if the burst was asked about before it came ({@link #claim}). */
        List<Part> parts = new ArrayList<>();
        /** Craft near it that are none of its parts: looked at once. */
        final Set<UUID> others = new HashSet<>();
        List<int[]> blocks;
        double[] mass;
        float[] had;
        int went;
        boolean begun;

        One(Hull h) {
            hull = h;
            parts.add(new Part(h.body, h.id, h.window, BlockPos.ZERO, h.pose));
        }
    }

    private final List<One> all = new ArrayList<>();
    private volatile @Nullable CompletableFuture<Void> work;
    /** Asked with a building before the burst: whether that answer is the burst's is not known yet ({@link #settled}, {@link #again}). */
    private volatile boolean waits;
    private volatile Known known;
    private volatile boolean dropped;
    private final double kg;
    private volatile boolean claimed;
    /** The burst, {@link System#nanoTime}: what goes later in it is not seen before. */
    private long moment;

    private Cells land;
    private double x, y, z;
    private final int low;

    /** Any thread. It is worked once it has been told how: {@link #alone}, or with a building ({@link Ruin.Beside}). @param land the world as it was */
    Aboard(ServerLevel level, List<Hull> hulls, Cells land, Blast burst) {
        for (Hull h : hulls) all.add(new One(h));
        this.land = land;
        low = level.getMinBuildHeight();
        kg = burst.out;
        x = burst.x;
        y = burst.y;
        z = burst.z;
    }

    /** The craft as the law takes them, the world counted from there. */
    private List<Together.Craft> crafts(int ox, int oy, int oz) {
        List<Together.Craft> l = new ArrayList<>();
        // each asking has its own: one that is not heard any more may still be worked
        Map<Stuff, Stuff> even = new IdentityHashMap<>();
        for (One o : all) {
            Hull h = o.hull;
            BoundingBox b = h.box;
            Set<BlockPos> holes = new HashSet<>(h.gone);
            // as it lay at the burst: where its parts are since is the server's thread's
            Craft.Pose p = h.pose;
            l.add(new Together.Craft((a, c, d) -> !b.isInside(a, c, d) || !holes.isEmpty() && holes.contains(new BlockPos(a, c, d)) ? Stuff.AIR : even(even, Matter.of(h.window.at(a, c, d))), b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ(),
                    Stance.of(new double[]{p.point().x, p.point().y, p.point().z}, new double[]{p.at().x - ox, p.at().y - oy, p.at().z - oz}, p.axes(), new double[]{p.speed().x, p.speed().y, p.speed().z}, new double[]{p.spin().x, p.spin().y, p.spin().z})));
        }
        return l;
    }

    private void begun(Together t) {
        for (int k = 0; k < all.size(); k++) {
            One o = all.get(k);
            List<int[]> blocks = t.blocks(k);
            o.mass = new double[blocks.size()];
            for (int i = 0; i < o.mass.length; i++) o.mass[i] = Matter.of(o.hull.window.at(blocks.get(i)[0], blocks.get(i)[1], blocks.get(i)[2])).mass();
            o.blocks = blocks;
        }
        // on few cores the craft's own physics wants the other one
        if (Cores.laws() > 2) WorkBudget.background("craft", () -> {
            t.ahead();
            return null;
        });
        told = System.nanoTime();
    }
    private long told;

    private void tells(Together t, boolean over) {
        long now = System.nanoTime();
        if (!over && now - told < TELLS) return;
        told = now;
        List<List<Lost>> lost = new ArrayList<>();
        List<float[]> pressed = new ArrayList<>();
        for (int k = 0; k < all.size(); k++) {
            lost.add(t.craft(k).stream().map(w -> new Lost(new BlockPos(w.x(), w.y(), w.z()), w.when(), new Vec3(w.v()[0], w.v()[1], w.v()[2]))).toList());
            pressed.add(t.pressed(k));
        }
        known = new Known(lost, pressed, over);
    }

    /** No building is asked with them: what the world has there stands in the way and is lost to nothing here. */
    synchronized void alone() {
        again();
        if (work != null) return;
        CompletableFuture<Void> end = new CompletableFuture<>();
        work = end;
        turn(null, end);
    }

    /** A little of it, and the rest after whoever waits for the thread: a great charge takes seconds. What is asked ahead goes by turns with what has come. */
    private void turn(@Nullable Together begun, CompletableFuture<Void> end) {
        WorkBudget.background(claimed ? "craft" : "craft ahead", () -> {
            try {
                Together t = begun;
                long began = System.nanoTime();
                stood = 0;
                boolean over = dropped;
                if (!over && t == null) {
                    int ox = Mth.floor(x), oz = Mth.floor(z);
                    Map<Stuff, Stuff> even = new IdentityHashMap<>();
                    t = Together.begin((a, b, c) -> even(even, known(land.at(a + ox, b + low, c + oz))), List.of(), crafts(ox, low, oz), x - ox, y - low, z - oz, kg);
                    begun(t);
                }
                while (!over && System.nanoTime() - began < TURN) {
                    aside(began);
                    over = t.on(Math.nextUp(t.now()));
                    tells(t, over);
                    over |= dropped;
                }
                if (over) end.complete(null);
                else turn(t, end);
            } catch (Throwable e) {
                end.completeExceptionally(e);
            }
            return null;
        });
    }
    private static final long TURN = 50_000_000;

    /** The building they were asked with is the burst's too. */
    void settled() {
        waits = false;
    }

    /** Whether they still lie in the building as they did when they were asked: a hull that has turned or slid leaves the gas other ways. */
    synchronized boolean lies() {
        return come == null || lies(come.hulls);
    }

    boolean lies(Aboard o) {
        return lies(o.all.stream().map(h -> h.hull).toList());
    }

    private boolean lies(List<Hull> now) {
        for (int i = 0; i < all.size(); i++) {
            Craft.Pose a = all.get(i).hull.pose, b = now.get(i).pose;
            if (a.at().distanceToSqr(b.at()) > SLID * SLID) return false;
            for (int k = 0; k < 9; k++) if (Math.abs(a.axes()[k] - b.axes()[k]) > TURNED) return false;
        }
        return true;
    }
    /** Half a block, and as much at the end of a hull of twenty. */
    private static final double SLID = .5, TURNED = .05;

    boolean waits() {
        return waits;
    }

    /** As it was when the burst came. */
    private record Come(List<Hull> hulls, Cells land, double x, double y, double z) {}

    private @Nullable Come come;

    /** The building, or where they lie in it, has changed since they were asked with it: they are asked anew as they lie now, and who still works the old question is not heard. */
    synchronized void again() {
        if (!waits) return;
        if (come != null) {
            for (int i = 0; i < all.size(); i++) all.get(i).hull = come.hulls.get(i);
            land = come.land;
            x = come.x;
            y = come.y;
            z = come.z;
        }
        work = null;
        known = null;
        waits = false;
    }

    /** With the building they stand in or by: whoever works that works them, and says when it is over or has failed. Null: they are worked already. {@code ahead}: the burst is still to come. */
    synchronized Ruin.@Nullable Beside with(boolean ahead) {
        if (work != null) return null;
        CompletableFuture<Void> end = new CompletableFuture<>();
        work = end;
        waits = ahead;
        return new Ruin.Beside() {
            @Override
            public Together begin(Cells world, int low, List<int[]> blocks, int x, int y, int z, double kg) {
                // where in its block the charge is matters to a hull that stands askew
                Aboard a = Aboard.this;
                boolean in = Mth.floor(a.x) == x && Mth.floor(a.y) == y + low && Mth.floor(a.z) == z;
                Together t = Together.begin((p, q, r) -> known(world.at(p, q, r)), blocks, crafts(0, low, 0), in ? a.x : x + .5, in ? a.y - low : y + .5, in ? a.z : z + .5, kg);
                begun(t);
                return t;
            }

            @Override
            public void told(Together t, boolean over) {
                synchronized (Aboard.this) {
                    if (work != end) return;
                    tells(t, over);
                }
                if (over) end.complete(null);
            }

            @Override
            public void failed(Throwable e) {
                end.completeExceptionally(e);
            }
        };
    }

    /** Whether any of them lies so near to that box of the world, x, y, z of its lowest and highest block. */
    boolean near(int[] box, double far) {
        for (One o : all) {
            BoundingBox b = o.hull.box;
            double r = .5 * Math.sqrt(Mth.square(b.getXSpan()) + Mth.square(b.getYSpan()) + Mth.square(b.getZSpan())) + far;
            Vec3 m = o.hull.pose.at();
            if (m.x > box[0] - r && m.x < box[3] + 1 + r && m.y > box[1] - r && m.y < box[4] + 1 + r && m.z > box[2] - r && m.z < box[5] + 1 + r) return true;
        }
        return false;
    }

    /** When the server's tick began, {@link System#nanoTime}; 0: it is between two. */
    private static volatile long tick;

    static void listen(IEventBus bus) {
        bus.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> tick = System.nanoTime() | 1);
        bus.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> tick = 0);
    }

    /** The craft's own physics goes on all cores at once, within the tick, and waits there for the last of them: while it does this thread stands aside, but for half of its time at most, or a server whose ticks follow on each other would never hear the end. */
    private void aside(long began) {
        long t = tick, from = System.nanoTime();
        if (t == 0 || 2 * stood > from - began) return;
        while (t == tick && 2 * (stood + System.nanoTime() - from) <= System.nanoTime() - began) LockSupport.parkNanos(200_000);
        stood += System.nanoTime() - from;
    }
    private long stood;

    /** ns between two tellings: some four a tick, so a tick is never long behind. */
    private static final long TELLS = 12_000_000;

    /** As {@link Blast#warm}: a made-up hull is blown a few times at the start, or the first one in play would stand for half a second until the law is compiled. */
    static void warm() {
        Stuff boards = Stuff.of(Material.BOARDS, 1).even();
        for (int k = 0; k < 4; k++) {
            Stance at = Stance.of(new double[]{6, 3, 3}, new double[]{0, 40, 0}, new double[]{.8, -.6, 0, .6, .8, 0, 0, 0, 1}, new double[]{k, 0, 0}, new double[3]);
            Together.begin((x, y, z) -> Stuff.AIR, List.of(), List.of(new Together.Craft((x, y, z) -> x > 0 && x < 11 && y > 0 && y < 6 && z > 0 && z < 6 || x == 0 && y == 2 && z == 3 ? Stuff.AIR : boards, 0, 0, 0, 11, 6, 6, at)), k % 2, 40 - 5 * (k / 2), 1, 1).on(.3);
        }
    }

    private static Stuff even(Map<Stuff, Stuff> kept, Stuff s) {
        // nothing and the unknown are asked for by what they are, not by what they say
        return s == Stuff.AIR || s == Stuff.UNKNOWN ? s : kept.computeIfAbsent(s, Stuff::even);
    }

    /** Past what was read there is no wall, or a long craft would have one through it. */
    private static Stuff known(Stuff s) {
        return s == Stuff.UNKNOWN ? Stuff.AIR : s;
    }

    /** Whether it has been asked the same: then its answer is that burst's. */
    boolean same(List<Hull> hulls, double kg) {
        if (Math.abs(this.kg - kg) > .05 * kg || hulls.size() != all.size()) return false;
        for (int i = 0; i < all.size(); i++) if (!all.get(i).hull.same(hulls.get(i))) return false;
        return true;
    }

    /** The burst has come: craft lie where they lie now. False: another has it, or it was let go. */
    synchronized boolean claim(List<Hull> now, Cells land, Blast burst) {
        if (claimed || dropped) return false;
        claimed = true;
        if (waits) come = new Come(now, land, burst.x, burst.y, burst.z);
        for (int i = 0; i < all.size(); i++) all.get(i).parts = new ArrayList<>(List.of(new Part(now.get(i).body, now.get(i).id, now.get(i).window, BlockPos.ZERO, now.get(i).pose)));
        return true;
    }

    boolean dropped() {
        return dropped;
    }

    /** Nobody will ask for it any more; one that is claimed goes on. */
    synchronized void drop() {
        dropped = !claimed;
    }

    /** When it went off. Server thread, before the first {@link #step}. */
    void at(long moment) {
        this.moment = moment;
    }

    /** Once a tick, server thread; true: over. */
    boolean step(ServerLevel level, Blasts.Waiting w) {
        boolean waits = this.waits;
        CompletableFuture<Void> work = waits ? null : this.work;
        boolean done = work != null && work.isDone();
        if (done && work.isCompletedExceptionally()) {
            // what went by touch has gone all the same
            for (One o : all) go(level, w, o, List.of(), null);
            work.exceptionally(e -> {
                BlastMod.LOG.error("The law of craft has failed at {}", w.at(), e);
                return null;
            });
            return true;
        }
        Known k = waits ? null : known;
        // what went by touch does not wait for the law
        for (int i = 0; i < all.size(); i++) go(level, w, all.get(i), k == null ? List.of() : k.lost.get(i), k == null ? null : k.pressed.get(i));
        return k == null ? done : k.over && (!w.breaks() || all.stream().allMatch(o -> o.went == k.lost.get(all.indexOf(o)).size()));
    }

    /** By craft what goes of it as it lay at the burst, and when, s after that: all of it once {@link #step} has said it is over. */
    Map<UUID, Map<BlockPos, Double>> went() {
        Map<UUID, Map<BlockPos, Double>> l = new HashMap<>();
        for (int i = 0; i < all.size(); i++) {
            Map<BlockPos, Double> m = new HashMap<>();
            for (BlockPos p : all.get(i).hull.gone) m.put(p, 0.);
            if (known != null) for (Lost b : known.lost.get(i)) m.put(b.at, b.when);
            l.put(all.get(i).hull.id, m);
        }
        return l;
    }

    private @Nullable Thrown thrown;

    private void go(ServerLevel level, Blasts.Waiting w, One o, List<Lost> lost, float @Nullable [] pressed) {
        if (thrown == null) thrown = new Thrown(level, w);
        split(level, o);
        if (pressed != null && w.order() != null) push(level, o, pressed);
        if (!w.breaks()) return;
        // what was cut by touch or flown through is dust where it was
        Map<BlockPos, @Nullable Vec3> now = new LinkedHashMap<>();
        if (!o.begun) for (BlockPos b : o.hull.gone) now.put(b, null);
        o.begun = true;
        for (double until = (System.nanoTime() - moment) / 1e9 + TICK; o.went < lost.size() && lost.get(o.went).when <= until; o.went++) now.put(lost.get(o.went).at, lost.get(o.went).speed);
        if (now.isEmpty()) return;
        for (Part p : o.parts) {
            List<Thrown.Piece> blocks = new ArrayList<>();
            for (var e : now.entrySet()) {
                BlockPos b = e.getKey();
                if (o.parts.size() == 1 || p.window.at(b.getX() + p.away.getX(), b.getY() + p.away.getY(), b.getZ() + p.away.getZ()).is(o.hull.window.at(b.getX(), b.getY(), b.getZ()).getBlock())) {
                    BlockPos at = b.offset(p.away);
                    blocks.add(new Thrown.Piece(at, e.getValue() == null ? null : p.pose.speed(Vec3.atCenterOf(at), e.getValue())));
                }
            }
            if (!blocks.isEmpty()) p.body.explode(level, w, p.window, blocks, thrown);
        }
        thrown.go();
    }

    /**
     * New craft where parts of this one should be by now are parts of it: a block of theirs lies where one of ours would, and so do their others by the same way.
     */
    private static void split(ServerLevel level, One o) {
        Set<UUID> ours = new HashSet<>();
        for (Part p : o.parts) ours.add(p.id);
        if (o.begun) for (Part p : List.copyOf(o.parts)) {
            BoundingBox b = o.hull.box;
            double reach = .5 * Math.sqrt(Mth.square(b.getXSpan()) + Mth.square(b.getYSpan()) + Mth.square(b.getZSpan())) + 1;
            for (Body s : p.body.others(level, p.pose.world(p.pose.point(), TICK), reach)) {
                UUID id = s.id();
                if (ours.contains(id) || o.others.contains(id)) continue;
                BoundingBox box = s.box();
                BlockWindow there = s.window(level);
                BlockPos away = way(level, o, p, s, box, there);
                if (away == null) {
                    o.others.add(id);
                    continue;
                }
                ours.add(id);
                o.parts.add(new Part(s, id, there, away, s.pose(level, middle(box))));
            }
        }
        o.parts.removeIf(p -> !p.body.there());
        for (Part p : o.parts) p.pose = p.body.pose(level, p.pose.point());
    }
    private static final double TICK = .05;

    private static Vec3 middle(BoundingBox b) {
        return new Vec3(b.minX() + .5 * b.getXSpan(), b.minY() + .5 * b.getYSpan(), b.minZ() + .5 * b.getZSpan());
    }

    /** By how much its blocks lie elsewhere than ours did; null: it is none of ours. */
    private static @Nullable BlockPos way(ServerLevel level, One o, Part p, Body s, BoundingBox box, BlockWindow there) {
        BlockPos first = null;
        for (BlockPos b : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) if (!there.at(b.getX(), b.getY(), b.getZ()).isAir()) {
            first = b.immutable();
            break;
        }
        if (first == null) return null;
        // it split off within the tick and has moved with its first half or all of it: of the ways by which its blocks are ours, the one that lies truest on them
        BlockPos best = null;
        double off = Double.MAX_VALUE;
        for (double ahead : new double[]{TICK, 0}) {
            Vec3 in = p.pose.own(s.pose(level, Vec3.atCenterOf(first)).at().subtract(p.pose.speed().scale(ahead)));
            BlockPos was = BlockPos.containing(in), away = first.subtract(was).offset(p.away);
            double d = in.distanceToSqr(Vec3.atCenterOf(was));
            if (d < off && same(o, box, there, away)) {
                off = d;
                best = away.immutable();
            }
        }
        return best;
    }

    private static boolean same(One o, BoundingBox box, BlockWindow there, BlockPos away) {
        int is = 0;
        for (BlockPos b : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState s = there.at(b.getX(), b.getY(), b.getZ());
            if (s.isAir()) continue;
            BlockPos was = b.subtract(away);
            if (!o.hull.box.isInside(was) || !o.hull.window.at(was.getX(), was.getY(), was.getZ()).is(s.getBlock())) return false;
            is++;
        }
        return is > 0;
    }

    /** What has pressed since the last tick, on each part by its own blocks. An explosion of the game has pushed them already, by Sable's own hand. */
    private static void push(ServerLevel level, One o, float[] pressed) {
        float[] had = o.had;
        if (had == pressed) return;
        o.had = pressed;
        for (Part p : o.parts) {
            double mass = 0, fx = 0, fy = 0, fz = 0, all = 0, px = 0, py = 0, pz = 0;
            for (int i = 0; i < o.mass.length; i++) {
                int[] b = o.blocks.get(i);
                int x = b[0] + p.away.getX(), y = b[1] + p.away.getY(), z = b[2] + p.away.getZ();
                if (!p.body.has(level, new BlockPos(x, y, z), o.hull.window.at(b[0], b[1], b[2]).getBlock())) continue;
                mass += o.mass[i];
                double a = pressed[3 * i] - (had == null ? 0 : had[3 * i]), c = pressed[3 * i + 1] - (had == null ? 0 : had[3 * i + 1]), d = pressed[3 * i + 2] - (had == null ? 0 : had[3 * i + 2]), q = Math.abs(a) + Math.abs(c) + Math.abs(d);
                fx += a; fy += c; fz += d;
                all += q;
                px += q * (x + .5); py += q * (y + .5); pz += q * (z + .5);
            }
            if (!(all > 0) || !(mass > 0)) continue;
            Vec3 v = new Vec3(fx / mass, fy / mass, fz / mass);
            if (v.lengthSqr() > 1e-8) p.body.push(new Vec3(px / all, py / all, pz / all), v);
        }
    }
}
