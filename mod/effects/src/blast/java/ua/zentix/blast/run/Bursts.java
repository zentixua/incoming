package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.Trace;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.BlastMod;
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Wave;
import ua.zentix.blast.law.Worn;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stream;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.Hangs;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.world.LawsOf;
import ua.zentix.world.WorldLaws;

/**
 * Bursts given to the engine of consequences in its own language ({@link LawsOf}): what goes of all that is built is its to say. One burst reaches bodies, lights and sounds when it goes off, by {@link Blast}, which also says what goes of soil and rock, of
 * trees and of what lies about by itself; the ground under a building goes when what stood on it has gone. A burst known before it comes is given to the engine ahead, in a name that only foresees, and called off when it is due: the real one
 * finds its answers ready. Nothing waits in a tick.
 */
public final class Bursts {
    /** The developer's switch between the two ways, and the only place that asks for it: {@code -Dzentix.law=new}. Until the new one has passed, the old one is what a player gets. */
    public static boolean on = "new".equals(System.getProperty("zentix.law"));
    /** More than this the gas of a charge among walls has not been run with (docs/design/laws/foundation.md, section 10), kg: its air would be hundreds of thousands of blocks. */
    private static final double MOST = 1000;

    /** A burst as the engine is given it: the open block it lies in, and what it has cut by touch or its body has flown through. */
    private record Lies(BlockPos at, double kg, List<BlockPos> cut) {}

    /** In whose name bursts are foreseen: nobody is asked or told of it, for it never comes. */
    private static final Cause FORESEES = Cause.of(WorldLaws.AHEAD, null, null, WorldRules.ALL);

    /** A burst that is known before it comes: where, and how strong. {@code what}: null for one of the game's. */
    record Fore(Vec3 at, double kg, @Nullable Detonation what) {}

    /** What was foreseen, and until when it may come. */
    private static final class Early {
        /** Who has said it; null: fuses of the game. */
        final @Nullable Object who;
        /** The tick in which it goes off. */
        final int due;
        /** Where, as it was said; of several the first. */
        final Vec3 at;
        CompletableFuture<List<Lies>> lies;
        /** What the engine was given; null: nothing yet. */
        @Nullable List<Lies> given;
        @Nullable List<Deed> deeds;
        /** The tick in which that would go off. */
        int comes;

        Early(@Nullable Object who, int due, Vec3 at) {
            this.who = who;
            this.at = at;
            this.due = due;
        }
    }

    /** One that has gone off, until the last block it takes has left its place. */
    private final class Gone {
        final Blasts.Waiting w;
        final Vec3 at;
        final Runnable gone;
        /** What the engine was given of it. */
        final List<Deed> deeds;
        final int since = now();
        /** The ground it digs under something built, and over each of those places the first that is no ground. */
        private final Blast ground;
        private final List<BlockPos> over = new ArrayList<>();
        private final BlockState[] was;
        /** Parts that are on their way out of the world. */
        private int parts = 1;
        private boolean told, answered;
        /** The engine's own tick in which it went off. */
        private final long began;

        Gone(Blasts.Waiting w, Vec3 at, Blast today, BlockWindow window, Houses in, boolean near, List<Deed> deeds, long began, Runnable gone) {
            this.began = began;
            this.deeds = deeds;
            this.w = w;
            this.at = at;
            this.gone = gone;
            ground = part();
            LongFunction<Stuff> land = in.land;
            LongPredicate built = in::is;
            Blast trees = part();
            if (near) {
                LongOpenHashSet bears = new LongOpenHashSet();
                for (int i = 0; i < today.size; i++) {
                    long p = today.place[i], top = top(p, land);
                    if (!built.test(p) && land.apply(p).name().equals("log")) trees.goes(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p), today.seconds[i], today.vx[i], today.vy[i], today.vz[i], today.crushed[i]);
                    // a charge in a wall lights now, and is no ground under what stands on it
                    if (built.test(p) || Matter.charge(land.apply(p)) || !built.test(top)) continue;
                    bears.add(p);
                    ground.goes(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p), today.seconds[i], today.vx[i], today.vy[i], today.vz[i], today.crushed[i]);
                    over.add(BlockPos.of(top));
                }
                // not physical: what goes right at the charge, and the cracks beside that hole, are as the game's own rule has them (Opening); all beyond is the engine's
                Map<Long, Float> beside = new HashMap<>();
                for (int i = 0; i < today.contact.size; i++) for (int k = 0; k < 27; k++) {
                    long p = BlockPos.asLong(today.contact.x[i] + k % 3 - 1, today.contact.y[i] + k / 3 % 3 - 1, today.contact.z[i] + k / 9 - 1);
                    if (built.test(p) && today.bent.containsKey(p)) beside.put(p, today.bent.get(p));
                }
                today.keep(p -> !built.test(p) && !bears.contains(p) && !land.apply(p).name().equals("log"));
                beside.forEach((p, v) -> today.bent.put((long) p, (float) v));
            }
            was = new BlockState[ground.size];
            for (int i = 0; i < was.length; i++) was[i] = window.at(BlockPos.getX(ground.place[i]), BlockPos.getY(ground.place[i]), BlockPos.getZ(ground.place[i]));
            goes(today, window, true, !near);
            // a tree beside a house comes down with its crown, and the house is not asked about by it
            if (trees.size > 0) goes(trees, window, false, true);
        }

        /** Ground whose building has gone goes too. True: all of it is over but what is on its way out. */
        boolean tick(Blasts.Going g, boolean works) {
            if (told) return true;
            if (ground.size > 0) {
                LongOpenHashSet open = new LongOpenHashSet();
                int n = 0;
                for (int i = 0; i < over.size(); i++) {
                    if (level.getChunkSource().getChunkNow(over.get(i).getX() >> 4, over.get(i).getZ() >> 4) == null) continue;
                    if (Hangs.built(Matter.of(level.getBlockState(over.get(i))))) continue;
                    // somebody may have put another block there since
                    if (level.getBlockState(BlockPos.of(ground.place[i])) == was[i]) open.add(ground.place[i]);
                }
                if (!open.isEmpty()) {
                    Blast b = part();
                    for (int i = 0; i < ground.size; i++) if (open.contains(ground.place[i])) b.goes(BlockPos.getX(ground.place[i]), BlockPos.getY(ground.place[i]), BlockPos.getZ(ground.place[i]), 0, ground.vx[i], ground.vy[i], ground.vz[i], ground.crushed[i]);
                    for (int i = 0; i < ground.size; i++) if (!open.contains(ground.place[i])) {
                        ground.place[n] = ground.place[i];
                        ground.vx[n] = ground.vx[i];
                        ground.vy[n] = ground.vy[i];
                        ground.vz[n] = ground.vz[i];
                        ground.crushed[n] = ground.crushed[i];
                        was[n] = was[i];
                        over.set(n++, over.get(i));
                    }
                    ground.size = n;
                    over.subList(n, over.size()).clear();
                    goes(b, blasts.world(level, g, BlockPos.containing(at)), false, false);
                }
            }
            if (works) return false;
            told = true;
            opened(Map.of());
            done();
            return true;
        }

        /** Whoever the gas comes to is asked about with the walls that open: as soon as it is known which, and when. {@code goes}: of all whose answer is known, by the engine's tick. */
        void opened(Map<Deed, Map<BlockPos, Long>> goes) {
            if (answered || !told && !goes.keySet().containsAll(deeds)) return;
            answered = true;
            List<Stream.Opens> walls = new ArrayList<>();
            for (Deed d : deeds) goes.getOrDefault(d, Map.of()).forEach((p, t) -> walls.add(new Stream.Opens(p.getX(), p.getY(), p.getZ(), Math.max(0, t - began) * .05)));
            gases.known(List.of(w), new double[1], walls);
        }

        private void goes(Blast b, BlockWindow window, boolean first, boolean falls) {
            parts++;
            blasts.goes(level, w, first, falls, window, b, this::done);
        }

        private void done() {
            if (--parts > 0) return;
            if (Trace.on()) Trace.write("ruin", at, now() - since, parts, "ticks until the last block it takes has left its place");
            gone.run();
        }
    }

    private final Blasts blasts;
    private final Gases gases;
    private final ServerLevel level;
    /** The craft round bursts that are about to be handed over. */
    final Map<Blasts.Waiting, Aboard> craft = new IdentityHashMap<>();
    final Fuses fuses;
    private final List<Gone> under = new ArrayList<>();
    private final List<Early> early = new ArrayList<>();
    /** Events of charges that others have given the engine in its own language: all else that a burst does is done here, and they are not given again. */
    private final List<UUID> others = new ArrayList<>();

    Bursts(Blasts blasts, ServerLevel level, Gases gases) {
        this.gases = gases;
        this.blasts = blasts;
        this.level = level;
        fuses = new Fuses(level);
    }

    private int now() {
        return level.getServer().getTickCount();
    }

    /** Whether this burst's blocks are the engine's to say. */
    static boolean takes(ServerLevel level, Blast today, double kg) {
        return on && WorldLaws.there(level) && kg <= MOST && today.out > .1 && today.wave.radius() > 0;
    }

    /** One that has gone off in this tick. {@code gone}: told when the last block it takes has left the world. */
    void add(Blasts.Waiting w, Vec3 at, Blast today, BlockWindow window, Runnable gone) {
        // the walls round it stand for them: the engine has no land that moves yet
        Aboard moves = craft.remove(w);
        if (moves != null) moves.alone();
        Houses in = new Houses(land(window));
        boolean near = near(today, in);
        if (w.items() >= 0) items.put(w.cause().event(), w.items());
        Begun early = begun.remove(w);
        List<Deed> deeds = new ArrayList<>(early == null ? List.of() : early.deeds);
        ua.zentix.laws.core.T.say("GOES OFF " + lies(at, today, in, near, w.order() == null ? List.of() : w.order().what().pierced()));
        if (!others.remove(w.cause().event()) && early == null) {
            List<Lies> as = lies(at, today, in, near, w.order() == null ? List.of() : w.order().what().pierced());
            for (Lies l : as) deeds.add(give(l, w.cause(), 0));
            came(w, as);
        }
        under.add(new Gone(w, at, today, window, in, near, deeds, early == null ? LawsOf.tick(level) : early.tick, gone));
    }

    /** Of the last bursts, what share of the blocks they grind to bits leave an item, if not as ever. */
    private final Map<UUID, Float> items = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Float> eldest) {
            return size() > 1024;
        }
    };

    /** Below 0: as ever. */
    float items(Cause by) {
        return items.getOrDefault(by.event(), -1f);
    }

    private Deed give(Lies l, Cause by, int in) {
        Deed d = LawsOf.level(level).give(Gift.at(LawsOf.spot(level, l.at), 0, LawsOf.cause(level, by)).put("tnt", l.kg), in * .05);
        if (!l.cut.isEmpty()) LawsOf.pierced(level, d, l.cut);
        LawsOf.worn(level, d, Destruction.cracks(level, new BoundingBox(l.at).inflatedBy(Wave.reach(1.8 * l.kg) + 2)));
        return d;
    }

    /** A charge goes off that somebody has given the engine: light, sound, harm and the ground are seen to as of any burst. */
    void other(BlockPos at, double kg, Cause cause) {
        if (cause.origin().equals(WorldLaws.AHEAD)) return;
        for (Gone g : under) if (g.w.cause().event().equals(cause.event())) return;
        for (Blasts.Waiting w : begun.keySet()) if (w.cause().event().equals(cause.event())) return;
        others.add(cause.event());
        Detonation.of(Vec3.atCenterOf(at), kg, cause).go(level, a -> {
            if (a != Detonation.Answer.WENT_OFF) others.remove(cause.event());
        });
    }

    private static LongFunction<Stuff> land(BlockWindow window) {
        return p -> Matter.of(window.at(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)));
    }

    private static Blast part() {
        Blast b = new Blast();
        b.told();
        return b;
    }

    /** Over a place of the ground the first that is no ground any more. */
    private static long top(long p, LongFunction<Stuff> land) {
        do p = BlockPos.offset(p, 0, 1, 0); while (land.apply(p).solid() && land.apply(p).natural());
        return p;
    }

    /** Whether it meets something built by more than its front. */
    private static boolean near(Blast today, Houses in) {
        for (int i = 0; i < today.size; i++) if (in.is(today.place[i]) || in.is(BlockPos.offset(today.place[i], 0, 1, 0))) return true;
        return false;
    }

    /** What belongs to a building, and is the engine's to take: it asks no tree and nothing that stands or lies about by itself ({@link Hangs#house}). */
    private static final class Houses {
        /** What hangs together with no wall among so many blocks has none: a fence round a field. */
        private static final int MOST = 4096;
        final LongFunction<Stuff> land;
        private final Long2BooleanOpenHashMap known = new Long2BooleanOpenHashMap();

        Houses(LongFunction<Stuff> land) {
            this.land = land;
        }

        boolean is(long p) {
            Stuff s = land.apply(p);
            // a charge in a block answers a blast by its own rule: it lights, and is no brick of the wall
            if (!Hangs.built(s) || Matter.charge(s)) return false;
            if (Hangs.house(s)) return true;
            if (known.containsKey(p)) return known.get(p);
            LongArrayList all = new LongArrayList(new long[]{p});
            LongOpenHashSet seen = new LongOpenHashSet(all);
            boolean house = false;
            for (int i = 0; i < all.size() && !house; i++) for (int k = 0; k < 27 && !house; k++) {
                int x = k % 3 - 1, y = k / 3 % 3 - 1, z = k / 9 - 1;
                long q = BlockPos.offset(all.getLong(i), x, y, z);
                if (x * x + y * y + z * z > 2 || seen.contains(q) || !Hangs.built(land.apply(q))) continue;
                house = Hangs.house(land.apply(q));
                if (all.size() == MOST) break;
                seen.add(q);
                all.add(q);
            }
            for (long q : all) known.put(q, house);
            return house;
        }
    }

    private static List<Lies> lies(Vec3 at, Blast today, Houses in, boolean near, List<BlockPos> pierced) {
        List<BlockPos> cut = new ArrayList<>();
        if (near) {
            // not physical: the game's own rule, Opening
            for (int i = 0; i < today.contact.size; i++) cut.add(new BlockPos(today.contact.x[i], today.contact.y[i], today.contact.z[i]));
            for (BlockPos p : pierced) if (!cut.contains(p)) cut.add(p);
            cut.removeIf(p -> !in.is(p.asLong()));
            cut.sort(null);
        }
        List<Lies> l = new ArrayList<>();
        l.add(new Lies(open(in.land, BlockPos.containing(at)), today.out, cut));
        if (today.inside != null && today.inside.out > .1) l.add(new Lies(new BlockPos(Mth.floor(today.inside.x), Mth.floor(today.inside.y), Mth.floor(today.inside.z)), today.inside.out, List.of()));
        return l;
    }

    /** A charge on a floor or a face may round into it: it lies before it. */
    private static BlockPos open(LongFunction<Stuff> land, BlockPos p) {
        if (!land.apply(p.asLong()).solid()) return p;
        for (BlockPos q : new BlockPos[]{p.above(), p.north(), p.south(), p.east(), p.west(), p.below()}) if (!land.apply(q.asLong()).solid()) return q;
        return p;
    }

    /** Some block a burst takes is still in its place. */
    public boolean busy() {
        return !under.isEmpty();
    }

    /** Once a tick, when all that goes off in it has. Server thread. */
    void tick(Blasts.Going g) {
        ua.zentix.laws.core.T.tick = now();
        if (!on || !WorldLaws.there(level)) {
            said.clear();
            return;
        }
        if (!under.isEmpty()) {
            Predicate<Deed> works = LawsOf.works(level);
            List<Deed> ask = new ArrayList<>();
            for (Gone o : under) if (!o.answered) ask.addAll(o.deeds);
            if (!ask.isEmpty()) {
                Map<Deed, Map<BlockPos, Long>> goes = LawsOf.goes(level, ask);
                for (Gone o : under) o.opened(goes);
            }
            // whoever is told may ask for more
            List<Gone> over = new ArrayList<>();
            for (Gone o : List.copyOf(under)) if (o.tick(g, o.deeds.stream().anyMatch(works))) over.add(o);
            under.removeAll(over);
        }
        int now = now();
        fuses.tick().forEach((due, l) -> ahead(g, null, l, due));
        for (Said s : said) ahead(g, s.who, List.of(s.what), s.due);
        said.clear();
        boarded.removeIf(b -> {
            if (now < b.due) return false;
            b.drop();
            return true;
        });
        for (Early e : List.copyOf(early)) {
            if (e.deeds == null && now < e.due + LATE) gives(e, now);
            // it has not come, and would go off by itself
            else if (now >= (e.deeds == null ? e.due + LATE : e.comes - 1)) {
                drops(e);
                early.remove(e);
            }
        }
    }

    /**
     * Ticks after the one it is due in for which a burst is foreseen, and it is called off before that: a round is a little late, and its charge goes off some ticks after it has struck. Called off sooner, the engine would let go of its land and of all it has
     * worked there, just before it is asked.
     */
    private static final int LATE = 12;

    /** What has been worked out since the last tick goes to the engine. Whoever says the same of his burst as before is expected as before: nothing of it is begun anew. */
    private void gives(Early e, int now) {
        if (!e.lies.isDone()) return;
        List<Lies> l = e.lies.join();
        Early before = e.who == null ? null : early.stream().filter(o -> o != e && e.who.equals(o.who)).findFirst().orElse(null);
        if (l == null) early.remove(e);
        else if (before != null && l.equals(before.given) && before.comes > e.due + 2 && before.comes <= e.due + 2 * LATE) {
            e.given = before.given;
            e.deeds = before.deeds;
            e.comes = before.comes;
            before.deeds = null;
        } else {
            e.given = l;
            e.comes = e.due + LATE;
            ua.zentix.laws.core.T.say("GIVES ahead due " + e.due + " now " + now + " " + l);
            e.deeds = new ArrayList<>(l.stream().map(g -> give(g, FORESEES, e.comes - now)).toList());
        }
        // not before the new one is there, or the engine would let go of the land between them
        if (before != null) {
            drops(before);
            early.remove(before);
        }
    }

    /** One of those that were foreseen has gone off and is the engine's: what was foreseen of it is over, whether it came as it was said or not. */
    private void came(Blasts.Waiting w, List<Lies> as) {
        Object who = w.order() == null || w.order().what().body() == null ? null : w.order().what().body().getUUID();
        for (Early e : List.copyOf(early)) {
            if (e.who != null && e.who.equals(who)) {
                drops(e);
                early.remove(e);
            } else if (e.who == null && e.deeds != null) for (int i = 0; i < e.deeds.size(); i++) {
                Lies g = e.given.get(i);
                if (e.deeds.get(i) != null && as.stream().anyMatch(l -> l.at.equals(g.at) && l.kg == g.kg)) {
                    e.deeds.get(i).end();
                    e.deeds.set(i, null);
                }
            }
        }
    }

    /** What the engine was given of a burst before its light and harm were counted, and in which of its ticks. */
    private record Begun(List<Deed> deeds, long tick) {}

    private final Map<Blasts.Waiting, Begun> begun = new IdentityHashMap<>();

    /** A round has struck where it said it would: what it does to what is built is the engine's from now on, and need not wait till all else of the burst is counted. */
    void strikes(Blasts.Waiting w) {
        if (!on || !WorldLaws.there(level) || !w.breaks() || w.kg() > MOST || w.order() == null || w.order().what().body() == null) return;
        Object who = w.order().what().body().getUUID();
        for (Early e : early) if (who.equals(e.who) && e.given != null && !e.given.isEmpty() && e.at.distanceToSqr(w.at()) < 1e-6) {
            List<Lies> as = e.given;
            List<Deed> deeds = new ArrayList<>();
            begun.put(w, new Begun(deeds, LawsOf.tick(level)));
            for (Lies l : as) deeds.add(give(l, w.cause(), 0));
            came(w, as);
            return;
        }
    }

    /** It did not go off after all: refused, or its laws have failed. */
    void fails(Blasts.Waiting w) {
        Begun b = begun.remove(w);
        if (b != null) b.deeds.forEach(Deed::end);
    }

    private static void drops(Early e) {
        if (e.deeds != null) for (Deed d : e.deeds) if (d != null) d.end();
    }

    /** {@link Detonation#ahead}. */
    void ahead(Object who, Detonation d, Vec3 at, int ticks) {
        aboard(who, d, at, ticks);
        // one that goes in deep asks for more land, one on a craft was for the craft alone
        if (d.deep() > 0 || !Craft.near(level, at, 1).isEmpty()) return;
        said.add(new Said(who, new Fore(at, d.kg(), d), now() + ticks));
    }

    /** A burst near craft, asked of them: who said it, until when it is kept. */
    private record Boarded(Object who, int due, CompletableFuture<@Nullable Aboard> asked) {
        void drop() {
            asked.thenAccept(a -> {
                if (a != null) a.drop();
            });
        }
    }

    private final List<Boarded> boarded = new ArrayList<>();
    /** Ticks an answer for craft is kept after its burst should have come. */
    private static final int KEPT = 20;

    /** Asks what it will do to the craft round it, as they lie now: whoever flies at one aims at it where it is, so the place in its frame is right though the craft flies on. */
    private void aboard(Object who, Detonation d, Vec3 at, int ticks) {
        Crafts crafts = Crafts.round(level, at, d.kg(), d.pierced(), Blast.CRATER);
        if (crafts == null) return;
        crafts.early = aboard();
        BoundingBox box = new BoundingBox(BlockPos.containing(at)).inflatedBy(Wave.FURTHEST + 2);
        BlockWindow left = BlockWindow.shot(level, box);
        LongOpenHashSet holes = new LongOpenHashSet();
        for (BlockPos p : d.pierced()) holes.add(p.asLong());
        List<Boarded> mine = boarded.stream().filter(b -> b.who.equals(who)).toList();
        boarded.add(new Boarded(who, now() + ticks + KEPT, WorkBudget.background("craft", () -> {
            Blast b = Blasts.count(d, at, d.kg(), Blast.CRATER, left, holes.isEmpty() ? left : BlockWindow.without(left, holes), holes, box, Worn.NONE, true);
            Aboard a = crafts.ask(b, new Sections(left, box), d.way());
            b.free();
            boolean known = a == null || crafts.early.contains(a);
            // what it said before stands if it is still the same, else it is let go
            if (!known) for (Boarded o : mine) o.drop();
            if (known) return null;
            a.alone();
            return a;
        }).exceptionally(e -> {
            BlastMod.LOG.error("Craft could not be asked ahead about a burst at {}", at, e);
            return null;
        })));
    }

    /** All that was asked of craft before its burst and is begun. */
    List<Aboard> aboard() {
        List<Aboard> l = new ArrayList<>();
        for (Boarded b : boarded) {
            Aboard a = b.asked.isDone() && !b.asked.isCompletedExceptionally() ? b.asked.join() : null;
            if (a != null && !a.dropped()) l.add(a);
        }
        return l;
    }

    /** {@link Detonation#off}. */
    void off(Object who) {
        said.removeIf(s -> s.who.equals(who));
        boarded.removeIf(b -> {
            if (!b.who.equals(who)) return false;
            b.drop();
            return true;
        });
        early.removeIf(e -> {
            if (!who.equals(e.who)) return false;
            drops(e);
            return true;
        });
    }

    /** Whether {@code who} has said something ahead that is not over, for tests. */
    public boolean expects(Object who) {
        return said.stream().anyMatch(s -> s.who.equals(who)) || boarded.stream().anyMatch(b -> b.who.equals(who)) || early.stream().anyMatch(e -> who.equals(e.who));
    }

    private record Said(Object who, Fore what, int due) {}

    /** What was said in this tick. */
    private final List<Said> said = new ArrayList<>();

    /** Works out what these will cut, over the land as it is now, and then has the engine foresee the rest. */
    private void ahead(Blasts.Going g, @Nullable Object who, List<Fore> of, int due) {
        List<Fore> in = new ArrayList<>();
        // TNT beside it goes off with it: that heap is known when it does
        for (Fore f : of) if (f.what != null || Heap.round(blasts.world(level, g, BlockPos.containing(f.at)), BlockPos.containing(f.at)).blocks.isEmpty()) in.add(f);
        // what was said before stands until this is known, unless that is not known yet either
        early.removeIf(e -> who != null && who.equals(e.who) && e.deeds == null);
        if (in.isEmpty()) return;
        in.sort(Comparator.comparingDouble((Fore f) -> f.at.y).thenComparingDouble(f -> f.at.x).thenComparingDouble(f -> f.at.z));
        Early e = new Early(who, due, in.getFirst().at);
        List<Supplier<List<Lies>>> ask = new ArrayList<>();
        for (Fore f : in) {
            BoundingBox box = new BoundingBox(BlockPos.containing(f.at)).inflatedBy(Wave.reach(1.8 * f.kg) + 2);
            BlockWindow left = BlockWindow.without(BlockWindow.shot(level, box), g.taken());
            Cells cracks = Destruction.cracked(level, box, Worn.NONE);
            ask.add(() -> {
                List<BlockPos> through = f.what == null ? List.of() : f.what.pierced();
                Blast b;
                if (f.what == null) {
                    b = new Blast();
                    Cells cells = Worn.of(new Sections(left, box), cracks);
                    b.run(cells, f.at.x, f.at.y, f.at.z, f.kg, 0, Blasts.grounded(cells, f.at) ? -1 : 0, 0, Blast.CRATER);
                } else {
                    LongOpenHashSet holes = new LongOpenHashSet();
                    for (BlockPos p : through) holes.add(p.asLong());
                    b = Blasts.count(f.what, f.at, f.kg, Blast.CRATER, left, holes.isEmpty() ? left : BlockWindow.without(left, holes), holes, box, cracks, false);
                }
                Houses at = new Houses(land(left));
                List<Lies> l = b.out > .1 && f.kg <= MOST ? lies(f.at, b, at, near(b, at), through) : List.of();
                b.free();
                return l;
            });
        }
        e.lies = WorkBudget.background("blast", () -> {
            try {
                List<Lies> all = new ArrayList<>();
                for (var a : ask) all.addAll(a.get());
                return all;
            } catch (RuntimeException x) {
                BlastMod.LOG.error("A burst at {} could not be worked out ahead", in.getFirst().at, x);
                return null;
            }
        });
        early.add(e);
    }
}
