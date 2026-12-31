package ua.zentix.fire.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.base.Base;
import ua.zentix.base.api.Wind;
import ua.zentix.fire.inside.Seen;
import ua.zentix.fire.law.Looks;
import ua.zentix.matter.Card;
import ua.zentix.matter.GlKeep;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.OwnLight;
import ua.zentix.scene.view.TrueEye;

/** The flames of all fires in sight: burning blocks that stand together share a box of flowing gas ({@link Flow}), finer near the eye. */
final class Flames {
    /** Metres kept free round what burns: beside, over and under it. */
    private static final int SIDE = 3, OVER = 6, UNDER = 1;
    /** Metres a box that has to grow grows beyond need on that side: fire creeps on block by block, and every growth moves all the gas. */
    private static final int SPARE = 3;
    /** A box holds burning blocks no further apart than this, and takes in a new one no further than that from the others. */
    private static final int WIDEST = 24, NEAR = 5;
    /** Cells of all boxes together; metres from which flames are not worth a flow. */
    private static final int MOST = 5_000_000, FAR = 256;
    /** Blocks read at one time, a millisecond or so. */
    private static final int READ = 30_000;

    private record Eye(Vec3 at, long tick) {}

    /** Ticks an eye that does not look any more still counts: a feed is not drawn in every frame. */
    private static final int LOOKS = 40;

    /** @param cells which cells of a block are solid @param none none is @param cold what goes to the card of one that does not burn */
    private record Shape(boolean[] cells, boolean none, byte[] cold) {}

    /** Burning blocks that share a box. */
    private static final class Blaze {
        int[] lo, hi;
        final Long2ByteOpenHashMap burns = new Long2ByteOpenHashMap();
        @Nullable Flow flow;
        @Nullable ByteBuffer cells;
        /** What was written of every block of the box: the block and how it burns. */
        BlockState @Nullable [] was;
        byte @Nullable [] wasBurning;
        int cold;
        /** Tick the blocks were last read. */
        long read = Long.MIN_VALUE;

        Blaze(BlockPos p) {
            lo = new int[] {p.getX(), p.getY(), p.getZ()};
            hi = lo.clone();
        }

        boolean takes(int[] p) {
            for (int i = 0; i < 3; i++) {
                if (p[i] < lo[i] - NEAR || p[i] > hi[i] + NEAR || Math.max(hi[i], p[i]) - Math.min(lo[i], p[i]) > WIDEST) return false;
            }
            return true;
        }

        double distance(Iterable<Vec3> eyes) {
            double least = Double.MAX_VALUE;
            for (Vec3 eye : eyes) least = Math.min(least, distance(eye));
            return least;
        }

        double distance(Vec3 eye) {
            return Math.sqrt(new AABB(lo[0], lo[1], lo[2], hi[0] + 1, hi[1] + 1, hi[2] + 1).distanceToSqr(eye));
        }

        /** Corners of the room its flames need. */
        int[] from() {
            return new int[] {lo[0] - SIDE, lo[1] - UNDER, lo[2] - SIDE};
        }

        int[] to() {
            return new int[] {hi[0] + SIDE + 1, hi[1] + OVER + 1, hi[2] + SIDE + 1};
        }

        void free() {
            if (flow != null) flow.free();
            if (cells != null) MemoryUtil.memFree(cells);
            flow = null;
            cells = null;
        }
    }

    private final List<Blaze> blazes = new ArrayList<>();
    private final Map<Integer, Map<BlockState, Shape>> shapes = new HashMap<>();
    private @Nullable ClientLevel level;
    /** Whoever looks, by what it is drawn into: the player and the camera feeds. The gas is one for all, as fine as the nearest of them needs. */
    private final Map<Integer, Eye> eyes = new HashMap<>();
    private final @Nullable Price price = Price.ON ? new Price() : null;
    private final Pace pace = new Pace();
    /** Ticks this client has gone through: the world's time is the server's, which once a second may set it a tick on or back, and the flames leapt with it. */
    private long ticks;
    private long looked;
    private boolean cold, broken;
    /** Where the card has no OpenGL 4.4 or cannot compute for us ({@link Card}), or its driver would not take the programs. */
    private final GameFire plain = new GameFire();

    private boolean able() {
        return !broken && Card.here().able() && GL.getCapabilities().OpenGL44;
    }

    /** After each tick of the client. */
    void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !mc.isPaused() && mc.level.tickRateManager().runsNormally()) ticks++;
    }

    void draw(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            clear();
            level = mc.level;
            if (level != null && able()) {
                GlKeep keep = new GlKeep();
                try {
                    Flow.make();
                    cold = true;
                } catch (IllegalStateException x) {
                    // a driver that will not take them: fire burns without flames, the game goes on
                    broken = true;
                    Base.LOG.error("Flames are off", x);
                } finally {
                    keep.restore();
                }
            }
        }
        if (level == null) return;
        Vec3 eye = e.getCamera().getPosition();
        FxViews.Surface view = FxViews.surface(e.getCamera());
        if (view == null) return;
        long tick = level.getGameTime();
        eyes.put(FxViews.secondary() ? view.framebuffer() : 0, new Eye(eye, tick));
        // the server sets the clock, and now and then a tick back
        eyes.values().removeIf(o -> Math.abs(tick - o.tick) > LOOKS);
        List<Vec3> all = eyes.values().stream().map(Eye::at).toList();
        if (!able()) {
            plain.draw(level, e, view, eye, all);
            return;
        }
        boolean look = tick >= looked + 4 || tick < looked;
        if (look) {
            looked = tick;
            gather(level, all);
        }
        Flow.sweep();
        // the game's time: it stands with a pause, and a film that is slow to draw still flows right
        int steps = pace.go(Pace.at(ticks, e.getPartialTick().getGameTimeDeltaPartialTick(false)));
        if (cold) {
            cold = false;
            if (blazes.isEmpty()) warm(e, view, eye);
        }
        if (blazes.isEmpty()) return;
        // Iris and Sodium go on from their own idea of the context
        GlKeep keep = new GlKeep();
        keep.clear();
        fit(level, all);
        if (look) read(level);
        Wind wind = Wind.at(level).low();
        List<Blaze> seen = new ArrayList<>();
        for (Blaze b : blazes) {
            AABB gas = b.flow == null ? null : b.flow.part();
            if (gas != null && e.getFrustum().isVisible(gas)) seen.add(b);
        }
        if (price != null) price.stamp();
        for (; steps > 0; steps--) {
            Flow.step(blazes.stream().map(b -> b.flow).filter(Objects::nonNull).toList(), Pace.STEP, pace.step(), wind.x() * wind.speed(), wind.z() * wind.speed());
        }
        Flow.look(seen.stream().map(b -> b.flow).toList());
        if (price != null) price.stamp();
        paint(e, view, seen);
        if (price != null) {
            price.stamp();
            price.end(seen.size(), blazes.stream().mapToInt(b -> b.flow == null ? 0 : b.flow.tiles()).sum());
        }
        keep.restore();
        BufferUploader.invalidate();
    }

    /** All that a flame asks of the card once, on still air: a driver makes a program ready at its first use, and that is not to be in the frame of the first flame. */
    private void warm(RenderLevelStageEvent e, FxViews.Surface view, Vec3 eye) {
        GlKeep keep = new GlKeep();
        keep.clear();
        BlockPos at = BlockPos.containing(eye);
        Blaze b = new Blaze(at);
        int size = 4;
        b.flow = new Flow(at.getX() - 2, at.getY() - 2, at.getZ() - 2, size, size, size, 6, null);
        // first as if fire had left it, or the programs that clear are not asked
        b.flow.solve(new boolean[size * size * size], 0, 0);
        boolean[] all = new boolean[size * size * size];
        Arrays.fill(all, true);
        b.flow.solve(all, 0, 0);
        Flow.step(List.of(b.flow), Pace.STEP, 0, 0, 0);
        Flow.look(List.of(b.flow));
        paint(e, view, new ArrayList<>(List.of(b)));
        b.free();
        keep.restore();
        BufferUploader.invalidate();
    }

    /** The world is gone: so is all that was kept of it. */
    void clear() {
        blazes.forEach(Blaze::free);
        blazes.clear();
        plain.clear();
        Flow.sweepAll();
        shapes.clear();
        eyes.clear();
        level = null;
    }

    private void paint(RenderLevelStageEvent e, FxViews.Surface view, List<Blaze> seen) {
        if (seen.isEmpty()) return;
        // the rays begin at the eye, and the sway of a walk moves it
        TrueEye from = TrueEye.of(e);
        Vec3 eye = from.at();
        Matrix4f m = from.camera();
        // the near ones first: a flame lets others through where it is thin, and where it does not they are not looked for
        seen.sort(Comparator.comparingDouble((Blaze b) -> b.distance(eye)));
        int behind = OwnLight.begin(view);
        RenderSystem.enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
        // the depth is written by the shader, which has looked at what stands there, and by the nearest box alone
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.colorMask(false, false, false, false);
        int x0 = view.width(), y0 = view.height(), x1 = 0, y1 = 0;
        for (Blaze b : seen) {
            // a small flame far away does not ask every pixel of the screen
            int[] part = part(b.flow.part().move(eye.reverse()), m, view.width(), view.height());
            if (part[2] <= 0 || part[3] <= 0) continue;
            RenderSystem.enableScissor(part[0], part[1], part[2], part[3]);
            OwnLight.next();
            b.flow.draw(m, eye.x, eye.y, eye.z, behind, pace.before(), pace.since(), pace.left());
            x0 = Math.min(x0, part[0]);
            y0 = Math.min(y0, part[1]);
            x1 = Math.max(x1, part[0] + part[2]);
            y1 = Math.max(y1, part[1] + part[3]);
        }
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(false);
        if (x1 > x0) {
            RenderSystem.enableScissor(x0, y0, x1 - x0, y1 - y0);
            OwnLight.next();
            // before a flame at the very eye too, whose depth is there by now
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            Flow.lay();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
        }
        RenderSystem.depthMask(true);
        RenderSystem.disableScissor();
        OwnLight.end(view);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
    }

    /** The part of the screen a box takes, in pixels: corner and size. */
    private static int[] part(AABB box, Matrix4f m, int width, int height) {
        float x0 = 1, y0 = 1, x1 = -1, y1 = -1;
        for (int k = 0; k < 8; k++) {
            Vector4f c = m.transform(new Vector4f((float) ((k & 1) == 0 ? box.minX : box.maxX), (float) ((k & 2) == 0 ? box.minY : box.maxY), (float) ((k & 4) == 0 ? box.minZ : box.maxZ), 1));
            // a corner beside or behind the eye: it may be anywhere
            if (c.w < .1f) return new int[] {0, 0, width, height};
            x0 = Math.min(x0, c.x / c.w);
            y0 = Math.min(y0, c.y / c.w);
            x1 = Math.max(x1, c.x / c.w);
            y1 = Math.max(y1, c.y / c.w);
        }
        int left = (int) Math.floor(Math.clamp(x0 * .5 + .5, 0, 1) * width), low = (int) Math.floor(Math.clamp(y0 * .5 + .5, 0, 1) * height);
        return new int[] {left, low, (int) Math.ceil(Math.clamp(x1 * .5 + .5, 0, 1) * width) - left, (int) Math.ceil(Math.clamp(y1 * .5 + .5, 0, 1) * height) - low};
    }

    /** Which box each burning block belongs to; it stays there as long as it burns, so no flame starts anew. */
    private void gather(ClientLevel level, List<Vec3> eyes) {
        for (Blaze b : blazes) b.burns.clear();
        List<long[]> homeless = new ArrayList<>();
        Seen.burning(level, (chunk, blocks) -> {
            int x0 = ChunkPos.getX(chunk) << 4, z0 = ChunkPos.getZ(chunk) << 4;
            // a town has a hundred boxes, a chunk a few
            List<Blaze> here = new ArrayList<>();
            for (Blaze b : blazes) if (b.lo[0] < x0 + 16 && b.hi[0] >= x0 && b.lo[2] < z0 + 16 && b.hi[2] >= z0) here.add(b);
            Seen.flames(level, chunk, (at, flames) -> {
                int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
                if (far(eyes, x, y, z)) return;
                for (Blaze b : here) {
                    if (b.lo[0] <= x && x <= b.hi[0] && b.lo[1] <= y && y <= b.hi[1] && b.lo[2] <= z && z <= b.hi[2]) {
                        b.burns.put(at, (byte) (flames * 85));
                        return;
                    }
                }
                homeless.add(new long[] {at, flames * 85});
            });
        });
        for (long[] h : homeless) {
            BlockPos at = BlockPos.of(h[0]);
            int[] p = {at.getX(), at.getY(), at.getZ()};
            Blaze to = null;
            for (Blaze b : blazes) if (to == null && b.takes(p)) to = b;
            if (to == null) blazes.add(to = new Blaze(at));
            for (int i = 0; i < 3; i++) {
                to.lo[i] = Math.min(to.lo[i], p[i]);
                to.hi[i] = Math.max(to.hi[i], p[i]);
            }
            to.burns.put(h[0], (byte) h[1]);
        }
        blazes.removeIf(b -> {
            b.cold = b.burns.isEmpty() ? b.cold + 1 : 0;
            // the last gas has burnt out by then
            if (b.cold < 15) return false;
            b.free();
            return true;
        });
        blazes.sort(Comparator.comparingDouble(b -> b.distance(eyes)));
    }

    private static boolean far(List<Vec3> eyes, int x, int y, int z) {
        for (Vec3 eye : eyes) if (eye.distanceToSqr(x, y, z) <= FAR * FAR) return false;
        return true;
    }

    private void read(ClientLevel level) {
        // those read longest ago first: a town has more blocks than one frame can read
        List<Blaze> old = new ArrayList<>(blazes);
        old.sort(Comparator.comparingLong(b -> b.read));
        int read = 0;
        for (Blaze b : old) {
            if (b.flow == null) continue;
            if (read > 0 && read + b.was.length > READ) break;
            read += b.was.length;
            b.read = looked;
            write(level, b, b.flow);
        }
    }

    /**
     * Gives the boxes their volumes, the near ones first: each what it needs, and room to grow from the cells that are left over. One new volume a frame, as
     * many at once would stop it; until its turn a box keeps the old one.
     */
    private void fit(ClientLevel level, List<Vec3> eyes) {
        long left = MOST;
        int[] fine = new int[blazes.size()];
        for (int i = 0; i < fine.length; i++) {
            Blaze b = blazes.get(i);
            fine[i] = fine(b, b.distance(eyes), left);
            left -= cells(b.from(), b.to(), fine[i]);
        }
        boolean made = false;
        for (int i = 0; i < fine.length; i++) {
            Blaze b = blazes.get(i);
            if (fine[i] == 0) {
                b.free();
                continue;
            }
            int[] lo = b.from(), hi = b.to();
            Flow f = b.flow;
            if (f != null) {
                int[] a = {f.x0, f.y0, f.z0}, c = {f.x0 + f.bx, f.y0 + f.by, f.z0 + f.bz};
                for (int k = 0; k < 3; k++) {
                    if (lo[k] < a[k]) a[k] = lo[k] - SPARE;
                    if (hi[k] > c[k]) c[k] = hi[k] + SPARE;
                }
                long more = cells(a, c, fine[i]) - cells(lo, hi, fine[i]);
                if (more <= left) {
                    left -= more;
                    lo = a;
                    hi = c;
                }
            }
            int bx = hi[0] - lo[0], by = hi[1] - lo[1], bz = hi[2] - lo[2];
            if (made || f != null && f.fine == fine[i] && f.x0 == lo[0] && f.y0 == lo[1] && f.z0 == lo[2] && f.bx == bx && f.by == by && f.bz == bz) continue;
            made = true;
            b.flow = f = new Flow(lo[0], lo[1], lo[2], bx, by, bz, fine[i], f);
            if (b.cells != null) MemoryUtil.memFree(b.cells);
            b.cells = MemoryUtil.memCalloc(f.cells() * 2);
            b.was = new BlockState[bx * by * bz];
            b.wasBurning = new byte[bx * by * bz];
            b.read = looked;
            write(level, b, f);
        }
    }

    /** Cells in a metre, by the distance and the cells that are left; 0: no room at all. */
    private static int fine(Blaze b, double distance, long left) {
        // a box a little behind its distance keeps its fineness, or it would start anew at every step of the player
        int fine = distance < 32 ? 6 : distance < 72 ? 4 : 2;
        if (b.flow != null && b.flow.fine == (distance < 40 ? 6 : distance < 84 ? 4 : 2)) fine = b.flow.fine;
        while (fine > 0 && cells(b.from(), b.to(), fine) > left) fine -= fine > 2 ? 2 : 1;
        return fine;
    }

    private static long cells(int[] lo, int[] hi, int fine) {
        return (long) (hi[0] - lo[0]) * (hi[1] - lo[1]) * (hi[2] - lo[2]) * fine * fine * fine;
    }

    /** What changed among the blocks of the box since the last time goes to the card. */
    private void write(ClientLevel level, Blaze b, Flow f) {
        var p = new BlockPos.MutableBlockPos();
        var known = shapes.computeIfAbsent(f.fine, k -> new HashMap<>());
        boolean moved = f.fading();
        int from = Integer.MAX_VALUE, to = -1, fine = f.fine;
        byte[] air = new byte[2 * fine * fine * fine], hot = new byte[air.length];
        for (int z = 0, at = 0; z < f.bz; z++) {
            for (int y = 0; y < f.by; y++) {
                // the world finds chunk and section anew for every block; a row of a box lies in two or three
                LevelChunkSection section = null;
                boolean outside = level.isOutsideBuildHeight(f.y0 + y);
                for (int x = 0; x < f.bx; x++, at++) {
                    p.set(f.x0 + x, f.y0 + y, f.z0 + z);
                    if (!outside && (x == 0 || (p.getX() & 15) == 0)) section = level.getChunk(p.getX() >> 4, p.getZ() >> 4).getSection(level.getSectionIndex(p.getY()));
                    BlockState s = outside ? Blocks.VOID_AIR.defaultBlockState() : section.hasOnlyAir() ? Blocks.AIR.defaultBlockState() : section.getBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15);
                    byte burning = b.burns.get(p.asLong());
                    if (s == b.was[at] && burning == b.wasBurning[at]) continue;
                    boolean fresh = b.was[at] == null;
                    b.was[at] = s;
                    moved |= burning == 0 != (b.wasBurning[at] == 0);
                    b.wasBurning[at] = burning;
                    // a new volume is empty as it is
                    if (fresh && burning == 0 && s.isAir()) continue;
                    from = Math.min(from, z);
                    to = z;
                    Shape shape = s.isAir() ? null : known.computeIfAbsent(s, k -> shape(k, level, p, fine));
                    byte[] cells = shape == null ? air : shape.cold;
                    if (burning != 0) cells(shape, burning, fine, cells = hot);
                    // by rows: a new box has millions of cells
                    for (int k = 0; k < fine; k++) {
                        for (int j = 0; j < fine; j++) b.cells.put(2 * (x * fine + f.nx * (y * fine + j + f.ny * (z * fine + k))), cells, 2 * fine * (j + fine * k), 2 * fine);
                    }
                }
            }
        }
        if (to >= 0) f.blocks(b.cells, from * fine, (to + 1) * fine);
        if (!moved) return;
        Wind wind = Wind.at(level).low();
        f.solve(reach(b.wasBurning, f), wind.x() * wind.speed(), wind.z() * wind.speed());
    }

    /** Blocks of the box that the flames of its burning blocks may come to: as much room as a box leaves round them. */
    private static boolean[] reach(byte[] burning, Flow f) {
        boolean[] in = new boolean[burning.length];
        for (int i = 0; i < in.length; i++) in[i] = burning[i] != 0;
        spread(in, 1, f.bx, SIDE, SIDE);
        spread(in, f.bx, f.by, UNDER, OVER);
        spread(in, f.bx * f.by, f.bz, SIDE, SIDE);
        return in;
    }

    /** Along one axis, {@code step} places from one to the next and {@code n} of them: so many back and on. */
    private static void spread(boolean[] in, int step, int n, int back, int on) {
        boolean[] was = in.clone();
        for (int i = 0; i < in.length; i++) {
            if (!was[i]) continue;
            int at = i / step % n;
            for (int k = Math.max(0, at - back); k <= Math.min(n - 1, at + on); k++) in[i + (k - at) * step] = true;
        }
    }

    /** Solid and burning, two bytes a cell of one block; {@code its} null: air, where burning fuel may lie. */
    private static void cells(@Nullable Shape its, byte burning, int fine, byte[] to) {
        int low = Math.max(1, fine / 3);
        for (int i = 0; i < to.length / 2; i++) {
            boolean in = its != null && its.cells[i];
            to[2 * i] = (byte) (in ? 255 : 0);
            // what has no body, a carpet of leaves or grass, burns at its foot
            to[2 * i + 1] = in || (its == null || its.none) && i / fine % fine < low ? burning : 0;
        }
    }

    private static Shape shape(BlockState b, ClientLevel level, BlockPos p, int fine) {
        boolean[] in = new boolean[fine * fine * fine];
        boolean none = true;
        for (AABB q : b.getCollisionShape(level, p).toAabbs()) {
            for (int k = 0; k < fine; k++) {
                for (int j = 0; j < fine; j++) {
                    for (int i = 0; i < fine; i++) {
                        if (!q.contains((i + .5) / fine, (j + .5) / fine, (k + .5) / fine)) continue;
                        in[i + fine * (j + fine * k)] = true;
                        none = false;
                    }
                }
            }
        }
        Shape its = new Shape(in, none, new byte[2 * in.length]);
        cells(its, (byte) 0, fine, its.cold);
        return its;
    }
}
