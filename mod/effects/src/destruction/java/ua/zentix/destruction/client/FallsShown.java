package ua.zentix.destruction.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import ua.zentix.base.api.Running;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.game.FallPackets;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.run.Shown;
import ua.zentix.scene.Scene;
import ua.zentix.scene.light.LateLight;
import ua.zentix.scene.light.WorldLight;
import ua.zentix.scene.view.ShaderPack;

/**
 * The falls a player sees. The server tells a tick of a fall at a time; between two of them the pieces go on by their own speed, never
 * further than told, so a server that is late shows a slower fall and not a jump.
 */
public final class FallsShown {
    /** Seconds a block takes from where its piece stopped to its cell; longest wait for the world to show it there. */
    private static final float SETTLES = .2f, WAITS = 1;
    private static final float TICK = .05f;
    /** A recording's past comes in portions this far apart at most, s. */
    private static final float PAUSES = .3f;

    private static final class One {
        final Shown shown;
        final Int2ObjectOpenHashMap<PieceMesh> meshes = new Int2ObjectOpenHashMap<>();
        final List<Settling> settling = new ArrayList<>();
        final Int2ObjectOpenHashMap<List<InTheWay>> solids = new Int2ObjectOpenHashMap<>();
        /** By block: who knows what its model was told of its place. */
        Before[] before = new Before[0];
        final Int2ObjectOpenHashMap<Making.Job> making = new Int2ObjectOpenHashMap<>();
        /** By block: with what it went, which is not seen to go before its place is seen empty. */
        Drawn.Together[] holds = new Drawn.Together[0];
        /** Blocks that have come to rest once. */
        final BitSet lay = new BitSet();
        /** By piece: all its blocks wait for. */
        final Int2ObjectOpenHashMap<Stands> stands = new Int2ObjectOpenHashMap<>();
        final Struck struck;
        /** Some of its pieces are no wall to smoke yet. */
        boolean owes;
        /** When the last word of the past came ({@link Shown#past}). */
        double heard;
        float credit;

        One(int x, int y, int z, double now) {
            heard = now;
            shown = new Shown(x, y, z);
            struck = new Struck(new BlockPos(x, y, z));
        }

        Making.Looks looks() {
            return new Making.Looks(shown.state, shown.fromX, shown.fromY, shown.fromZ, before);
        }
    }

    /** {@code of}: which of the piece's blocks tells where it stood; {@code whole}: all of them wait. */
    private record Stands(Drawn.Together[] holds, int of, boolean whole) {
        static final Stands NOT = new Stands(new Drawn.Together[0], 0, false);

        static Stands of(One o, Shown.Part p) {
            ReferenceOpenHashSet<Drawn.Together> all = new ReferenceOpenHashSet<>();
            Drawn.Together last = null;
            int of = 0;
            boolean whole = true;
            for (int i = 0; i < p.block.length; i++) {
                Drawn.Together t = p.block[i] < o.holds.length ? o.holds[p.block[i]] : null;
                if (t == null || t.share() >= 1) {
                    whole = false;
                    continue;
                }
                if (t != last) all.add(last = t);
                of = i;
            }
            return all.isEmpty() ? NOT : new Stands(all.toArray(Drawn.Together[]::new), of, whole);
        }

        /** None of its sections is given to be built without it yet. */
        boolean waits() {
            if (!whole) return false;
            for (Drawn.Together t : holds) if (t.begun()) return false;
            return true;
        }

        boolean waitsFor(Drawn.Together t) {
            for (Drawn.Together h : holds) if (h == t) return true;
            return false;
        }
    }

    private static final class Settling {
        final Shown.Lies lies;
        final Quaternionf end;
        final PieceMesh mesh;
        final double began;
        final long frame;
        /** Seconds it has been there, and when the world had it there (with {@link #hold}). */
        float age;
        double there;
        /** The section it lies in, since the world has it there. */
        @Nullable
        Drawn.Hold hold;

        Settling(Shown.Lies lies, PieceMesh mesh, Clock clock) {
            began = clock.now();
            frame = clock.frames();
            this.lies = lies;
            this.mesh = mesh;
            end = square(lies.turn());
        }
    }

    private final Int2ObjectOpenHashMap<One> all = new Int2ObjectOpenHashMap<>();
    private final RandomSource random = RandomSource.create();
    private final FirstDraws firsts = new FirstDraws();
    private final GameSections game = new GameSections();
    private final Clock clock = new Clock(Util::getNanos);
    private final Drawn drawn = new Drawn(new Drawn.Sections() {
        private Drawn.Sections now() {
            return Drawn.sodium != null ? Drawn.sodium : game;
        }

        @Override
        public void about(long section) {
            now().about(section);
        }

        @Override
        public int asked(long section, int looks) {
            return now().asked(section, looks);
        }

        @Override
        public boolean waits(long section) {
            return now().waits(section);
        }

        @Override
        public int begun(long section) {
            return now().begun(section);
        }

        @Override
        public int shown(long section) {
            return now().shown(section);
        }
    }, clock);
    /** In the order they let go. */
    private final List<Going> going = new ArrayList<>();
    /** Light of falls that is looked at once more, some in each frame ({@link #relit}). */
    private final List<Relit> late = new ArrayList<>();
    private final Making making = new Making();
    /** Of the last frame. */
    @Nullable
    private Frustum view;
    /** For a film and a scene that goes a tick a frame: what is made aside is waited for, or the falls would be later in it the slower the machine. */
    public boolean exact;
    /** For the lab. */
    public int faces, pieces;
    public long drawNs;
    /** What the ticks told since it was last cleared took on the render thread, and blocks that left the world with them. */
    public long toldNs, toldMost;
    public int gone;

    public boolean busy() {
        return !all.isEmpty();
    }

    // ---- what the server tells ----

    void began(Running.Shown<FallPackets.Whole> e) {
        BlockPos o = e.state().origin();
        One one = new One(o.getX(), o.getY(), o.getZ(), clock.now());
        all.put(e.id(), one);
        origins.put(e.id(), o);
        try {
            one.shown.read(e.state().told());
        } catch (IllegalStateException x) {
            broken(e.id(), x);
            return;
        }
        // blocks that went before this player came: the server's own word is in the world already, and rubble may lie in their cells
        one.shown.left.clear();
        one.credit = TICK;
        changes(Minecraft.getInstance().level, one, null);
    }

    void ended(Running.Shown<FallPackets.Whole> e) {
        origins.remove(e.id());
        over(all.remove(e.id()));
    }

    private void broken(int id, IllegalStateException e) {
        DestructionMod.LOG.warn("Destruction: a fall is not shown to its end: {}", e.getMessage());
        origins.remove(id);
        over(all.remove(id));
    }

    private static void over(@Nullable One o) {
        if (o == null) return;
        o.struck.give();
        o.making.values().forEach(Making.Job::off);
        o.solids.values().forEach(w -> w.forEach(Scene::remove));
    }

    /** @param news false: a recording run to another place, over a world that is there already ({@link Running#through}) */
    /** What is known of a tick before the render thread has it: {@code out}: its blocks are out of a copy of the world already. */
    private record Read(Shown.Ahead ahead, Vacated out) {}

    /** Where the falls that are shown begin, for the thread that reads of them. */
    private final ConcurrentHashMap<Integer, BlockPos> origins = new ConcurrentHashMap<>();

    /** On the thread that reads the packet: all of a great tick that can be made without the render thread; the rest is for that. What the server says next waits for this, so its order stays. */
    Consumer<Level> receive(long of, byte[] told) {
        int id = (int) of;
        Read read = null;
        ClientLevel level = Minecraft.getInstance().level;
        BlockPos o = origins.get(id);
        // a block takes four bytes at least
        if (level != null && o != null && told.length > 4 * Relit.FEW) try {
            Shown.Ahead a = Shown.Ahead.of(told, o.getX(), o.getY(), o.getZ());
            if (a != null && a.state.length > Relit.FEW) read = new Read(a, new Vacated(level, a.x, a.y, a.z, a.state));
        } catch (RuntimeException e) {
            // the render thread gave a palette another entry while it was copied, or the packet is broken: then it is found there
            DestructionMod.LOG.debug("Destruction: a tick of a fall is not made ahead", e);
        }
        Read made = read;
        return in -> Running.hear(news -> told(id, told, made, news));
    }

    private void told(int id, byte[] told, @Nullable Read read, boolean news) {
        One o = all.get(id);
        if (o == null) return;
        long t = System.nanoTime();
        told(id, o, told, read, news);
        t = System.nanoTime() - t;
        toldNs += t;
        toldMost = Math.max(toldMost, t);
    }

    private void told(int id, One o, byte[] told, @Nullable Read read, boolean news) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        go(o, o.credit);
        try {
            o.shown.read(told, read == null ? null : read.ahead);
        } catch (IllegalStateException e) {
            broken(id, e);
            return;
        }
        o.credit = TICK;
        if (!news) {
            for (Shown.Lies l : o.shown.lies) lies(o.shown, l);
            o.shown.past();
            o.heard = clock.now();
        } else holes(level, o.shown);
        changes(level, o, read);
    }

    /** The past is told to its end: what flies there is not in its wall as well. */
    private void holes(ClientLevel level, Shown s) {
        if (s.holes.isEmpty()) return;
        int n = 0;
        int[] x = new int[s.holes.size()], y = new int[x.length], z = new int[x.length], state = new int[x.length];
        for (var e : s.holes.entrySet()) {
            x[n] = e.getKey().x;
            y[n] = e.getKey().y;
            z[n] = e.getKey().z;
            state[n++] = s.state[e.getValue()];
        }
        s.holes.clear();
        Vacated out = new Vacated(level, x, y, z, state);
        out.fit();
        out.go();
        out.open();
        relit(level, out.lit).finish();
        mark(out.marks);
    }

    /** Light after what went; once more when light that came for these chunks before is in, for it is laid over this ({@link LateLight}). */
    Relit relit(ClientLevel level, List<Relit.Changed> lit) {
        if (LateLight.waits(level)) LateLight.after(level, () -> late.add(new Relit(level, lit)));
        return new Relit(level, lit);
    }

    /** Whether some of it is left. */
    boolean late(@Nullable ClientLevel level) {
        late.removeIf(l -> !l.of(level) || l.step());
        return !late.isEmpty();
    }

    /** The sections are to be built anew. */
    private static void mark(LongSet sections) {
        var mc = Minecraft.getInstance();
        if (mc.level != null) for (long s : sections) mc.levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
    }

    /** The block looks from now on as it lies: a half, a turned log. */
    private static void lies(Shown s, Shown.Lies l) {
        s.state[l.block()] = Block.getId(Materials.lies(Block.stateById(s.state[l.block()]), l.turn(), l.block()));
    }

    /** Blocks go and bodies come in the same breath. */
    private void changes(ClientLevel level, One o, @Nullable Read read) {
        Shown s = o.shown;
        if (!s.left.isEmpty()) leave(level, o, read);
        for (Shown.Lies l : s.lies) o.settling.add(new Settling(seen(o, l), o.looks().mesh(new int[]{l.block()}, new int[1], new int[1], new int[1], 0, 0, 0), clock));
        for (Shown.Lies l : s.lies) lies(s, l);
        IntOpenHashSet laid = new IntOpenHashSet();
        for (Shown.Lies l : s.lies) laid.add(l.block());
        s.lies.clear();
        bits(level, s);
        o.struck.take(s);
        broken(o);
        o.meshes.keySet().removeIf(id -> !s.parts.containsKey(id));
        o.stands.keySet().removeIf(id -> !s.parts.containsKey(id));
        o.making.int2ObjectEntrySet().removeIf(e -> {
            if (s.parts.containsKey(e.getIntKey())) return false;
            e.getValue().off();
            return true;
        });
        // smoke goes round a piece from the frame its blocks are gone to the frame they stand again
        o.solids.int2ObjectEntrySet().removeIf(e -> {
            if (s.parts.containsKey(e.getIntKey())) return false;
            // broken up in the air, its pieces go on: nothing takes its place
            boolean lies = false;
            for (int b : e.getValue().getFirst().blocks()) lies |= laid.contains(b);
            e.getValue().forEach(lies ? Scene::remove : Scene::vanish);
            return true;
        });
        solids(o);
    }

    /** Each new piece is drawn in this very frame: with the faces it had in the one it broke off, until its own are made. */
    private static void broken(One o) {
        Int2ObjectOpenHashMap<List<Shown.Part>> into = new Int2ObjectOpenHashMap<>();
        for (Shown.Part p : o.shown.parts.values()) {
            if (p.from >= 0 && !o.meshes.containsKey(p.id) && !o.shown.parts.containsKey(p.from) && o.meshes.containsKey(p.from)) into.computeIfAbsent(p.from, k -> new ArrayList<>()).add(p);
        }
        for (var e : into.int2ObjectEntrySet()) {
            List<Shown.Part> parts = e.getValue();
            PieceMesh[] rough = PieceMesh.broken(o.meshes.get(e.getIntKey()), parts);
            for (int i = 0; i < rough.length; i++) o.meshes.put(parts.get(i).id, rough[i]);
        }
    }

    /** What let go is out of the world at once, and is seen to go when all is ready that shows it ({@link #ready}). */
    private void leave(ClientLevel level, One o, @Nullable Read read) {
        Shown s = o.shown;
        if (o.holds.length < s.count) {
            int size = Math.max(s.count, o.holds.length * 2);
            o.holds = Arrays.copyOf(o.holds, size);
            // other threads read the old one
            o.before = Arrays.copyOf(o.before, size);
        }
        int done = 0;
        if (read != null) {
            Shown.Ahead a = read.ahead;
            done = a.state.length;
            Vacated out = read.out.of(level) ? read.out : new Vacated(level, a.x, a.y, a.z, a.state);
            out.fit();
            Before before = new Before(level, a.from, null, a.x, a.y, a.z, a.state, out);
            Arrays.fill(o.before, a.from, a.from + done, before);
            out.go();
            if (out.went > 0) {
                Going g = new Going(level, o, out, drawn.later(out.touched), before);
                if (out.all()) {
                    Arrays.fill(o.holds, a.from, a.from + done, g.together);
                    Stands all = new Stands(new Drawn.Together[]{g.together}, 0, true);
                    for (Shown.Part p : a.whole()) if (s.parts.get(p.id) == p) o.stands.put(p.id, all);
                } else for (int i = 0; i < done; i++) if (out.gone(i)) o.holds[a.from + i] = g.together;
                going(g, done);
            }
        }
        int n = s.left.size() - done;
        if (n > 0) {
            int[] numbers = Arrays.copyOfRange(s.left.elements(), done, done + n), x = new int[n], y = new int[n], z = new int[n], state = new int[n];
            for (int i = 0; i < n; i++) {
                int b = numbers[i];
                x[i] = s.liesX[b];
                y[i] = s.liesY[b];
                z[i] = s.liesZ[b];
                state[i] = s.state[b];
            }
            Vacated out = new Vacated(level, x, y, z, state);
            out.fit();
            // before the first of them goes: a model may ask for its neighbours
            Before before = new Before(level, 0, numbers, x, y, z, state, n > Relit.FEW ? out : null);
            for (int b : numbers) o.before[b] = before;
            out.go();
            if (out.went > 0) {
                Going g = new Going(level, o, out, drawn.later(out.touched), before);
                for (int i = 0; i < n; i++) if (out.gone(i)) o.holds[numbers[i]] = g.together;
                going(g, n);
            }
        }
        s.left.clear();
    }

    private void going(Going g, int n) {
        gone += g.out.went;
        // a few are ready in this very frame
        if (n <= Relit.FEW) {
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (Relit.Changed c : g.out.lit) for (LongArrayList l : List.of(c.under(), c.open(), c.always())) for (long p : l) g.level.getChunkSource().getLightEngine().checkBlock(at.set(p));
            go(g);
            return;
        }
        g.light = relit(g.level, g.out.lit);
        going.add(g);
    }

    /** Blocks that are gone from the world while the screen still shows their wall. */
    private static final class Going {
        final ClientLevel level;
        final One of;
        final Vacated out;
        final Drawn.Together together;
        final Before before;
        @Nullable
        Relit light;
        @Nullable
        CompletableFuture<Void> lights;
        /** Whose light that is. */
        final Map<PieceMesh, int[]> shone = new IdentityHashMap<>();
        /** Blocks of it drawn {@link #early}. */
        int early, unseen;
        Going(ClientLevel level, One of, Vacated out, Drawn.Together together, Before before) {
            this.level = level;
            this.of = of;
            this.out = out;
            this.together = together;
            this.before = before;
        }
    }

    /** Blocks of pieces still unmade that are made in the frame they are wanted in. */
    private static final int AT_ONCE = 1500;
    /** Blocks drawn early in the first frame; in each after it twice as many as there are already. */
    private static final int EARLY = 3000;
    /** The longest wait for all that, s: then it is one long frame after all. */
    private static final float READY = 1;

    /** The light is there, and so are the pieces but for a few. */
    private boolean ready(Going g) {
        if (exact || !all.containsValue(g.of) || g.together.over(READY)) return true;
        early(g);
        if (!g.light.step() || !g.before.done.isDone()) return false;
        int left = 0;
        for (Shown.Part p : g.of.shown.parts.values()) {
            Stands w = stands(g.of, p);
            if (!w.waits() || !w.waitsFor(g.together)) continue;
            Making.Job j = g.of.making.get(p.id);
            if (j == null || !j.done()) left += p.block.length;
        }
        if (left > AT_ONCE) return false;
        if (g.lights == null) lights(g);
        return g.lights.isDone() && g.unseen == 0;
    }

    /**
     * What is drawn for the first time takes five times as long as later, and the pieces of a tower are a hundred thousand faces. They are drawn over the wall they are still, some more in each frame,
     * before it goes.
     */
    private static void early(Going g) {
        int more = Math.max(EARLY, 2 * g.early), left = 0;
        for (Shown.Part p : g.of.shown.parts.values()) {
            PieceMesh m = g.of.meshes.get(p.id);
            if (m == null || m.early || !stands(g.of, p).waitsFor(g.together)) continue;
            if (more > 0) {
                more -= p.block.length;
                g.early += p.block.length;
                m.early = true;
            } else left += p.block.length;
        }
        g.unseen = left;
    }

    /** The light of its pieces once their wall is gone. */
    private void lights(Going g) {
        List<Runnable> all = new ArrayList<>();
        for (Shown.Part p : g.of.shown.parts.values()) {
            PieceMesh m = g.of.meshes.get(p.id);
            if (m == null || !stands(g.of, p).waitsFor(g.together)) continue;
            Vector3f at = p.at(new Vector3f());
            Quaternionf turn = p.turn(new Quaternionf());
            int[] light = new int[p.block.length];
            g.shone.put(m, light);
            all.add(() -> {
                Vector3f c = new Vector3f();
                for (int k = 0; k < p.block.length; k++) {
                    turn.transform(c.set(p.lx[k] - p.cx, p.ly[k] - p.cy, p.lz[k] - p.cz)).add(at);
                    light[k] = light(g.level, g.of.shown.x0 + c.x, g.of.shown.y0 + c.y, g.of.shown.z0 + c.z);
                }
            });
        }
        g.lights = making.lights(all);
    }

    /** From now on the sections are built without them, and smoke comes in. */
    private void go(Going g) {
        // it was not waited for any longer
        if (g.light != null) g.light.finish();
        LongSet owed = drawn.released(g.together);
        if (g.level != Minecraft.getInstance().level) return;
        mark(g.out.marks);
        mark(owed);
        g.out.open();
        int now = Minecraft.getInstance().levelRenderer.getTicks();
        if (g.lights != null && g.lights.isDone()) g.shone.forEach((m, light) -> {
            m.light = light;
            m.lit = now - (m.part.id & 3);
        });
        drawn.begins(g.together, g.out.touched);
        solids(g.of);
    }

    /** Big pieces become walls to smoke, but for those whose wall is there yet. */
    private void solids(One o) {
        Shown s = o.shown;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vector3f at = new Vector3f();
        int others = 0, blocks = 0;
        for (Shown.Part p : s.parts.values()) if (!o.solids.containsKey(p.id) && !o.making.containsKey(p.id) && !stands(o, p).waits()) blocks += p.block.length;
        Making.Looks looks = null;
        o.owes = false;
        for (One x : all.values()) for (var w : x.solids.values()) others += w.size();
        for (Shown.Part part : s.parts.values()) if (part.block.length >= InTheWay.LEAST && !o.solids.containsKey(part.id) && !stands(o, part).waits()) {
            Making.Job j = o.making.get(part.id);
            if (j == null && blocks > AT_ONCE) {
                if (looks == null) looks = o.looks();
                j = job(o, part, looks, eye);
            }
            // smoke comes round it some frames late rather than the frame
            if (j != null && !j.done()) {
                o.owes = true;
                continue;
            }
            part.at(at);
            List<InTheWay> w = InTheWay.of(s, part, others, eye.distanceTo(new Vec3(s.x0 + at.x, s.y0 + at.y, s.z0 + at.z)), j != null ? j::boxes : most -> InTheWay.boxes(part, most));
            if (w.isEmpty()) continue;
            o.solids.put(part.id, w);
            others += w.size();
            w.forEach(Scene::add);
        }
        making.go();
    }

    private Making.Job job(One o, Shown.Part p, Making.Looks looks, Vec3 eye) {
        Vector3f at = new Vector3f();
        place(o, p, at, new Quaternionf());
        double x = o.shown.x0 + at.x, y = o.shown.y0 + at.y, z = o.shown.z0 + at.z;
        Making.Job j = making.add(p, looks, view == null || sees(view, x, y, z, p.radius + 1), eye.distanceToSqr(x, y, z) < InTheWay.FAR * InTheWay.FAR);
        o.making.put(p.id, j);
        return j;
    }

    /** A block that comes to rest while its piece has not caught up yet ({@link #place}) goes to its cell from where it was drawn. */
    private static Shown.Lies seen(One o, Shown.Lies l) {
        int b = l.block();
        float k = b < o.holds.length && o.holds[b] != null ? o.holds[b].share() : 1;
        // rubble that fell on did not stand in its first place
        if (o.lay.get(b)) k = 1;
        o.lay.set(b);
        if (k >= 1) return l;
        Shown s = o.shown;
        Vector3f from = new Vector3f(s.fromX[b] - s.x0 + .5f, s.fromY[b] - s.y0 + .5f, s.fromZ[b] - s.z0 + .5f).lerp(l.from(), k);
        return new Shown.Lies(b, l.x(), l.y(), l.z(), from, new Quaternionf().slerp(l.turn(), k));
    }

    /** Bits in the game's own particles; blows give dust and sound ({@link Struck}). */
    private void bits(ClientLevel level, Shown s) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        int left = 400;
        for (Shown.Bit b : s.bits) {
            double x = s.x0 + b.at().x, y = s.y0 + b.at().y, z = s.z0 + b.at().z, far = eye.distanceToSqr(x, y, z);
            int n = far < 32 * 32 ? 6 : far < 96 * 96 ? 3 : far < 200 * 200 ? 1 : 0;
            var bit = new BlockParticleOption(ParticleTypes.BLOCK, Block.stateById(s.state[b.block()]));
            for (int i = 0; i < n && left > 0; i++, left--)
                level.addParticle(bit, true, x + spread(.4), y + spread(.4), z + spread(.4), b.speed().x / 20 + spread(.1), b.speed().y / 20 + spread(.1), b.speed().z / 20 + spread(.1));
        }
        s.bits.clear();
    }

    private double spread(double by) {
        return (random.nextDouble() - random.nextDouble()) * by;
    }

    // ---- between ----

    private static void go(One o, float dt) {
        if (dt <= 0) return;
        o.shown.go(dt);
        o.credit -= dt;
    }

    void frame() {
        var mc = Minecraft.getInstance();
        // the motion between two words of the server goes on by a short step, or a long frame throws pieces about; waits go by the clock
        float dt = Math.min(.1f, clock.frame(mc.isPaused()));
        double now = clock.time();
        drawn.go();
        for (int i = 0; i < going.size(); ) if (ready(going.get(i))) go(going.remove(i));
        else i++;
        late(mc.level);
        if (all.isEmpty()) drawn.clear();
        if (all.isEmpty() || mc.level == null || mc.isPaused()) return;
        for (One o : all.values()) {
            if (now - o.heard > PAUSES && !o.shown.holes.isEmpty()) holes(mc.level, o.shown);
            go(o, Math.min(dt, o.credit));
            if (o.owes) solids(o);
            for (int i = o.settling.size() - 1; i >= 0; i--) {
                Settling s = o.settling.get(i);
                s.age = (float) Math.max(0, now - s.began);
                // the world shows a block some frames after it has it: till then the body stays
                BlockPos at = new BlockPos(s.lies.x(), s.lies.y(), s.lies.z());
                if (!mc.level.getBlockState(at).isAir()) {
                    if (s.hold == null) {
                        s.there = now;
                        s.hold = drawn.changed(SectionPos.asLong(at));
                    }
                }
                if (s.age > SETTLES && s.hold != null && now - s.there > SETTLES && !s.hold.stands() || clock.over(s.began, s.frame, WAITS)) o.settling.remove(i);
            }
        }
    }

    // ---- the picture ----

    void builds(AddSectionGeometryEvent e) {
        game.builds(e);
    }

    /**
     * Where a piece is drawn. Its blocks are gone from the world, but the wall they stood in is on the screen until its sections are built anew: till then the piece stands
     * there too, whole, and then goes where the fall has it. {@code at} from the event's origin; returns the way it has come, 0 to 1.
     */
    private static float place(One o, Shown.Part p, Vector3f at, Quaternionf turn) {
        p.at(at);
        p.turn(turn);
        Stands w = stands(o, p);
        float k = 1;
        for (Drawn.Together t : w.holds) k = Math.min(k, t.share());
        if (k >= 1) return 1;
        int of = w.of;
        Shown s = o.shown;
        int b = p.block[of];
        Vector3f stood = new Vector3f(s.liesX[b] - s.x0 + .5f - p.lx[of] + p.cx, s.liesY[b] - s.y0 + .5f - p.ly[of] + p.cy, s.liesZ[b] - s.z0 + .5f - p.lz[of] + p.cz);
        at.set(stood.lerp(at, k));
        turn.set(new Quaternionf().slerp(turn, k));
        return k;
    }

    private static boolean sees(Frustum view, double x, double y, double z, float r) {
        return view.isVisible(new AABB(x - r, y - r, z - r, x + r, y + r, z + r));
    }

    private record Wanted(One of, Shown.Part part) {}

    /**
     * Faces of the pieces that come into sight. A house that lets go needs thousands in one frame, for its blocks are gone in that frame: the
     * game's other threads help, and this one takes part, so it never waits for a thread that is busy with something else.
     */
    private void meshes(Frustum view) {
        List<Wanted> wanted = new ArrayList<>();
        Vector3f at = new Vector3f();
        Quaternionf turn = new Quaternionf();
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        this.view = view;
        int blocks = 0, rough = 0;
        for (One o : all.values()) for (PieceMesh m : o.meshes.values()) if (m.rough && !o.making.containsKey(m.part.id)) rough += m.part.block.length;
        for (One o : all.values()) {
            Making.Looks looks = null;
            for (Shown.Part p : o.shown.parts.values()) {
                PieceMesh m = o.meshes.get(p.id);
                if (m != null && !m.rough) continue;
                Making.Job j = o.making.get(p.id);
                if (j != null && j.mesh() != null) {
                    o.meshes.put(p.id, j.mesh().after(m, p));
                    continue;
                }
                place(o, p, at, turn);
                double x = o.shown.x0 + at.x, y = o.shown.y0 + at.y, z = o.shown.z0 + at.z;
                boolean seen = sees(view, x, y, z, p.radius + 1);
                if (j == null && (m != null ? rough > AT_ONCE : stands(o, p).waits())) {
                    if (looks == null) looks = o.looks();
                    j = job(o, p, looks, eye);
                }
                if (!seen || m != null && j != null && !j.done() || hidden(o, p)) continue;
                wanted.add(new Wanted(o, p));
                blocks += p.block.length;
            }
        }
        making.go();
        if (wanted.isEmpty()) return;
        wanted.sort((a, b) -> b.part.block.length - a.part.block.length);
        PieceMesh[] made = new PieceMesh[wanted.size()];
        Making.now(made.length, blocks, i -> made[i] = wanted.get(i).of.looks().mesh(wanted.get(i).part));
        for (int i = 0; i < made.length; i++) {
            Wanted w = wanted.get(i);
            w.of.meshes.put(w.part.id, made[i].after(w.of.meshes.get(w.part.id), w.part));
        }
    }

    private static Stands stands(One o, Shown.Part p) {
        return o.stands.computeIfAbsent(p.id, id -> Stands.of(o, p));
    }

    /** The wall it is still stands on the screen whole: the piece would be drawn over itself. */
    private static boolean hidden(One o, Shown.Part p) {
        Stands w = stands(o, p);
        if (!w.waits()) return false;
        PieceMesh m = o.meshes.get(p.id);
        if (m != null && m.early) return false;
        for (Drawn.Together t : w.holds) if (!t.bare.isEmpty()) {
            Shown s = o.shown;
            for (int b : p.block) if (t.bare.contains(SectionPos.asLong(s.liesX[b] >> 4, s.liesY[b] >> 4, s.liesZ[b] >> 4))) return false;
        }
        return true;
    }

    void draw(Vec3 eye, Frustum view) {
        faces = pieces = 0;
        FirstDraws.code();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        RenderType first = firsts.next(buffers, null);
        if (first != null) buffers.endBatch(first);
        else if (Minecraft.getInstance().level != null && !firsts.cracks(Minecraft.getInstance().level)) firsts.bits(Minecraft.getInstance().level, eye);
        PieceMesh play = firsts.play(false);
        if (play != null) for (PieceMesh.Layer l : play.layers) {
            put(buffers, null, l, unseen(play));
            buffers.endBatch(l.type());
        }
        // a shader pack's shadow map comes before the frame's own sections
        if (!ShaderPack.shadows()) {
            drawn.look();
            game.frame(!drawn.busy());
        }
        if (all.isEmpty()) return;
        long t = System.nanoTime();
        for (RenderType type : draw(buffers, null, eye, view)) buffers.endBatch(type);
        drawNs = System.nanoTime() - t;
    }

    /** The same bodies into the shadow map of a shader pack. */
    void shadows(MultiBufferSource buffers, PoseStack.Pose sun, Frustum view, Vec3 eye) {
        firsts.next(buffers, sun);
        PieceMesh play = firsts.play(true);
        if (play != null) for (PieceMesh.Layer l : play.layers) put(buffers, sun, l, unseen(play));
        if (!all.isEmpty()) draw(buffers, sun, eye, view);
    }

    private static final List<RenderType> LAYERS = List.of(RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout());

    private record Placed(PieceMesh mesh, Matrix3f turn, float x, float y, float z) {}

    /** {@code sun}: null for the player's own view, whose turn is the game's; the kinds of drawing used. */
    private java.util.Set<RenderType> draw(MultiBufferSource buffers, @Nullable PoseStack.Pose sun, Vec3 eye, Frustum view) {
        var mc = Minecraft.getInstance();
        List<Placed> placed = new ArrayList<>();
        Quaternionf q = new Quaternionf();
        Vector3f at = new Vector3f();
        int now = mc.levelRenderer.getTicks();
        // the order a chunk is drawn in: char and moss lie on the solid face under them
        java.util.Set<RenderType> used = new java.util.LinkedHashSet<>(LAYERS);
        meshes(view);
        for (One o : all.values()) {
            Shown s = o.shown;
            for (Shown.Part p : s.parts.values()) {
                float gone = place(o, p, at, q);
                double x = s.x0 + at.x, y = s.y0 + at.y, z = s.z0 + at.z;
                if (!sees(view, x, y, z, p.radius + 1) || hidden(o, p)) continue;
                PieceMesh m = o.meshes.get(p.id);
                if (m.lit < 0 || now - m.lit > 3) {
                    // by turns: a tower's pieces let go in one tick
                    m.lit = m.lit < 0 ? now - (p.id & 3) : now;
                    Vector3f c = new Vector3f();
                    for (int k = 0; k < p.block.length; k++) {
                        p.centre(k, c);
                        m.light[k] = light(mc.level, s.x0 + c.x, s.y0 + c.y, s.z0 + c.z);
                    }
                }
                // the wall it stood in is drawn under it as well: a hair nearer to the eye, it alone is seen
                float near = gone == 0 && sun == null ? .999f : 1;
                placed.add(new Placed(m, new Matrix3f().set(q).scale(near), (float) (x - eye.x) * near, (float) (y - eye.y) * near, (float) (z - eye.z) * near));
                if (sun == null) pieces++;
            }
            for (Settling l : o.settling) {
                float k = Math.min(1, l.age / SETTLES);
                k = k * k * (3 - 2 * k);
                Vector3f from = l.lies.from();
                double x = from.x + (l.lies.x() - s.x0 + .5f - from.x) * k + s.x0, y = from.y + (l.lies.y() - s.y0 + .5f - from.y) * k + s.y0, z = from.z + (l.lies.z() - s.z0 + .5f - from.z) * k + s.z0;
                if (!view.isVisible(new AABB(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1))) continue;
                if (l.mesh.lit < 0) {
                    l.mesh.lit = now;
                    l.mesh.light[0] = light(mc.level, x, y, z);
                }
                placed.add(new Placed(l.mesh, new Matrix3f().set(q.set(l.lies.turn()).slerp(l.end, k)), (float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z)));
            }
        }
        for (Placed p : placed) for (PieceMesh.Layer l : p.mesh.layers) used.add(l.type());
        // one kind of drawing after another: every change from one to the next is a draw call of its own
        for (RenderType type : used) for (Placed p : placed) for (PieceMesh.Layer l : p.mesh.layers) if (l.type() == type) {
            int shown = put(buffers, sun, l, p);
            if (sun == null) faces += shown;
        }
        return used;
    }

    /** Light of the place; inside a block that stands, of the one above it. */
    private static int light(ClientLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        for (int up = 0; up < 3 && level.getBlockState(p).isSolidRender(level, p); up++) p.move(0, 1, 0);
        return WorldLight.at(level, p);
    }

    /** Turned some way before the eye, a thousandth of a millimetre big. */
    private Placed unseen(PieceMesh m) {
        Vector3f to = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
        return new Placed(m, new Matrix3f().rotateXYZ(random.nextFloat() * 6, random.nextFloat() * 6, 0).scale(1e-6f), to.x * 4, to.y * 4, to.z * 4);
    }

    private static int put(MultiBufferSource buffers, @Nullable PoseStack.Pose sun, PieceMesh.Layer l, Placed at) {
        // ice lets the light through
        if (sun != null && l.type() == RenderType.translucentMovingBlock()) return 0;
        PieceMesh m = at.mesh;
        Matrix3f t = at.turn;
        float x = at.x, y = at.y, z = at.z;
        // the way to the sun
        float sx = 0, sy = 0, sz = 0;
        if (sun != null) {
            Matrix4f to = sun.pose();
            sx = to.m02();
            sy = to.m12();
            sz = to.m22();
        }
        VertexConsumer out = buffers.getBuffer(l.type());
        int shown = 0;
        float[] c = l.corners(), n = l.normals();
        for (int i = 0; i < l.faces(); i++) {
            int f = l.face(i);
            float ax = n[f * 3], ay = n[f * 3 + 1], az = n[f * 3 + 2];
            float nx = t.m00 * ax + t.m10 * ay + t.m20 * az, ny = t.m01 * ax + t.m11 * ay + t.m21 * az, nz = t.m02 * ax + t.m12 * ay + t.m22 * az;
            int o = f * PieceMesh.Layer.FACE;
            // faces turned away are half of all: they are not sent
            float mx = c[o] + c[o + 16] + 2 * m.ox, my = c[o + 1] + c[o + 17] + 2 * m.oy, mz = c[o + 2] + c[o + 18] + 2 * m.oz;
            float wx = (t.m00 * mx + t.m10 * my + t.m20 * mz) / 2 + x, wy = (t.m01 * mx + t.m11 * my + t.m21 * mz) / 2 + y, wz = (t.m02 * mx + t.m12 * my + t.m22 * mz) / 2 + z;
            if (l.type() == RenderType.solid() && (sun == null ? nx * wx + ny * wy + nz * wz > 0 : nx * sx + ny * sy + nz * sz < 0)) continue;
            // the game's shades of a block's sides, for any turn
            float shade = l.shade()[f] ? nx * nx * .6f + nz * nz * .8f + ny * ny * (ny > 0 ? 1 : .5f) : 1;
            int light = l.glows()[f] ? LightTexture.FULL_BRIGHT : m.light[m.own == null ? l.block()[f] : m.own[l.block()[f]]];
            for (int k = 0; k < 4; k++, o += PieceMesh.Layer.CORNER) {
                float px = c[o] + m.ox, py = c[o + 1] + m.oy, pz = c[o + 2] + m.oz;
                float qx = t.m00 * px + t.m10 * py + t.m20 * pz + x, qy = t.m01 * px + t.m11 * py + t.m21 * pz + y, qz = t.m02 * px + t.m12 * py + t.m22 * pz + z;
                (sun == null ? out.addVertex(qx, qy, qz) : out.addVertex(sun, qx, qy, qz))
                        .setColor(c[o + 5] * shade, c[o + 6] * shade, c[o + 7] * shade, 1).setUv(c[o + 3], c[o + 4]).setLight(light).setNormal(nx, ny, nz);
            }
            shown++;
        }
        return shown;
    }

    /** The nearest turn in which a cube fits the grid. */
    private static Quaternionf square(Quaternionf q) {
        Vector3f x = q.transform(new Vector3f(1, 0, 0)), y = q.transform(new Vector3f(0, 1, 0));
        float ax = Math.abs(x.x), ay = Math.abs(x.y), az = Math.abs(x.z);
        if (ax >= ay && ax >= az) {
            x.set(Math.signum(x.x), 0, 0);
            y.x = 0;
        } else if (ay >= az) {
            x.set(0, Math.signum(x.y), 0);
            y.y = 0;
        } else {
            x.set(0, 0, Math.signum(x.z));
            y.z = 0;
        }
        ax = Math.abs(y.x);
        ay = Math.abs(y.y);
        az = Math.abs(y.z);
        if (ax >= ay && ax >= az) y.set(Math.signum(y.x), 0, 0);
        else if (ay >= az) y.set(0, Math.signum(y.y), 0);
        else y.set(0, 0, Math.signum(y.z));
        return new Quaternionf().setFromNormalized(new Matrix3f(x, y, new Vector3f(x).cross(y)));
    }
}
