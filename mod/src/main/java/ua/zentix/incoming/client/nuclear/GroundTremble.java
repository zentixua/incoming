package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.fx.CameraShake;
import ua.zentix.incoming.client.fx.particle.Fx;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.GroundTremor;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The ground under the player before the wave of one detonation comes, and as it passes ({@link GroundTremor}): the camera trembles a little, dust
 * trickles off roofs and ledges, pebbles hop, water near shivers; in a mine crumbs and dust fall from the ceilings. All of it is this client's picture: no block changes, nothing is
 * asked of the server, and only chunks the client has are read. Whoever makes the sound of the ground asks {@link #now}.
 */
public final class GroundTremble {
    /**
     * The ground at the player now.
     *
     * @param tremor the two pushes, as strong as the style shows them ({@code ground_tremor}; the times are the law's): when each comes, how strong, how fast it swings (s of the detonation's age, m/s, Hz)
     * @param age    of the detonation, s
     * @param depth  under the surface, m; 0 in the open
     * @param first  how strong the straight push is felt now, 0..1
     * @param wave   the same of what the wave does to the ground: it swells until the front and dies away
     * @param panes  how hard panes and dishes rattle, 0..1: from 1.4 cm/s (USGS instrumental intensity), all of it at 4.7; for the sound
     */
    public record Now(GroundTremor tremor, double age, double depth, double first, double wave, double panes) {}

    /** So deep under the top of the land and without a ray of the sky one is in a mine, not in a house, m. */
    private static final double MINE = 5;
    /** Ceilings are looked for so far round the eye, blocks. */
    private static final double ROOM = 9;
    /** Places looked at each tick for a crumb, a drop. */
    private static final int LOOKS = 48, CRUMBS = 40;
    /** Cracks in a mine and edges of roofs that let go, how often a rested one does at full strength (share of ticks), and how far round the eye roof edges are looked for, blocks. */
    private static final int LEAKS = 34, EDGES = 48;
    private static final int EAVES = 13, ROWS = 3;
    private static final double OFTEN = .7, OFTEN_MINE = .5;
    /** Pebbles in all and how far round the feet, blocks. */
    private static final int PEBBLES = 240;
    private static final double STONES = 4.4;

    private final ClientNuclear.Active a;
    private final RandomSource random;
    @Nullable private Now now;
    private double before = Double.NaN;

    GroundTremble(ClientNuclear.Active a) {
        this.a = a;
        random = RandomSource.create(a.d.seed() ^ 0x7E3301L);
    }

    /** What the ground does at the player this tick; null: nothing (not yet, over, too far, a detonation the client only learned of later). */
    @Nullable
    public Now now() {
        return now;
    }

    void tick() {
        long from = System.nanoTime();
        shake();
        longest = Math.max(longest, System.nanoTime() - from);
    }

    /** Longest tick of it so far, ns ({@link #describe}). */
    private long longest;

    private void shake() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        now = null;
        hop = 0;
        if (!a.live || p == null || level == null) return;
        double t = a.ticks(0) / 20;
        Vec3 feet = p.position();
        // long past here: the law need not be asked
        if (t > a.d.arrivalTicks(feet.distanceTo(a.d.burst())) / 20 + PAST) return;
        LevelChunk chunk = level.getChunkSource().getChunkNow(Mth.floor(feet.x) >> 4, Mth.floor(feet.z) >> 4);
        if (chunk == null) return;
        int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(feet.x) & 15, Mth.floor(feet.z) & 15) + 1;
        Vec3 eye = p.getEyePosition();
        double under = top - feet.y;
        boolean mine = under >= MINE && level.getBrightness(LightLayer.SKY, BlockPos.containing(eye)) == 0;
        double depth = mine ? under : 0;
        GroundTremor g = tremor(a.d, mine ? new Vec3(feet.x, top, feet.z) : feet, depth, rock(chunk, feet)).shown(IncomingConfig.CLIENT.groundTremor.get());
        double last = before;
        before = t;
        if (t > g.end() || GroundTremor.felt(Math.max(g.firstMps(), g.frontMps())) <= 0) return;
        double first = GroundTremor.felt(g.first(t)), wave = GroundTremor.felt(g.wave(t));
        now = new Now(g, t, depth, first, wave, mine ? 0 : Math.clamp((g.mps(t) - .014) / .033, 0, 1));
        boolean own = mc.gameRenderer.getMainCamera().getPosition().distanceTo(eye) <= NEAR;
        if (own) seek(level, eye, mine);
        // a paused replay ticks on at one age: nothing new shakes, and grains would only pile up
        if (t < g.firstAt() || !(t > last)) return;
        // the ground shakes who stands on it, or sits in what stands on it; a craft in the air stands on none
        boolean feels = (CameraShake.standing(p) || p.isPassenger() && p.getVehicle().onGround()) && grounded(chunk, feet);
        if (feels) {
            if (last < g.firstAt()) CameraShake.ground((mine ? UNDER : 1) * GroundTremor.felt(g.firstMps()), 1 / g.hz() + BODY, 20 * (t - g.firstAt()), true, a.d.seed());
            CameraShake.tremble(mine ? UNDER * wave : wave);
            // the wave passes overhead: its slap comes down through the rock; in the open the front's own jolt says it
            if (mine && last < g.frontAt() && t >= g.frontAt())
                CameraShake.ground(SLAP * GroundTremor.felt(g.frontMps()), 2 / g.hz() + BODY, 20 * (t - g.frontAt()), true, a.d.seed() + 1);
        }
        double shaking = mine ? Math.max(first, wave) : freely(g.mps(t));
        // what falls and rises is seen from the player's own eyes
        if (!own) return;
        // of several bursts at once the one that shakes most is seen
        for (ClientNuclear.Active o : ClientNuclear.detonations())
            if (o != a && o.tremble.now != null && Math.max(o.tremble.now.first, o.tremble.now.wave) > Math.max(first, wave)) return;
        trickle(level, mine, shaking, last < g.firstAt() || last < g.frontAt() && t >= g.frontAt());
        if (mine) crumbs(level, eye, shaking);
        else drops(level, feet, Math.max(first, wave));
        hop = g.hop(t);
        if (hop > 0) pebbles(level, feet, g.hz());
    }

    /** After the front, s: the slowest ground (tens of Mt) is still by then. */
    private static final double PAST = 60;

    /** The world's own ground is under the feet, not a craft's deck. */
    private static boolean grounded(LevelChunk chunk, Vec3 feet) {
        for (double down = .1; down < 3; down++) if (!chunk.getBlockState(BlockPos.containing(feet.x, feet.y - down, feet.z)).isAir()) return true;
        return false;
    }

    /** The body goes on swaying so long after a jolt, s ({@code GroundShake.BODY_RING_S}). */
    private static final double BODY = .4;
    /**
     * How much stronger the view shakes in a mine, where no wind and no jolt of the front comes after, and how much stronger yet at the slap of the wave overhead
     * (presentation: a push down at once, not a swing).
     */
    private static final double UNDER = 1.6, SLAP = 2;
    /** No grain falls nearer to the eye than this, blocks. */
    private static final double CLOSE = 2.5;
    /** A camera within so many blocks of the head is the player's own. */
    private static final double NEAR = 6;

    /** Its law and classes, run in the background at world entry ({@link ClientNuclear#warm}): new to Java, they took 33 ms of the tick after a session's first flash. */
    static double warm(Detonation d) {
        double sum = 0;
        for (Class<?> c : new Class<?>[]{Pebble.class, Grit.class, Leak.class, Now.class, Fx.Spec.class}) sum += c.getDeclaredFields().length;
        for (int m = 500; m < 6000; m += 250) {
            GroundTremor g = tremor(d, new Vec3(m, d.groundY(), 0), m % 500 == 0 ? 0 : 20, m % 500 != 0).shown(2);
            for (double t = 0; t < 20; t += .5) sum += GroundTremor.felt(g.first(t)) + GroundTremor.felt(g.wave(t)) + g.hop(t) + freely(g.mps(t));
        }
        return sum;
    }

    /** The law at {@code surface}, a point of the open ground, and {@code depth} m under it. */
    public static GroundTremor tremor(Detonation d, Vec3 surface, double depth, boolean rock) {
        double r = surface.distanceTo(d.burst()), step = Math.min(8, r / 2), front = d.arrivalTicks(r);
        double speed = step > 0 ? 2 * step * 20 / Math.max(d.arrivalTicks(r + step) - d.arrivalTicks(r - step), 1e-6) : 1e6;
        return GroundTremor.of(d.yieldKt(), d.hobMetres(), d.metres(r), d.psi(surface), depth, rock, front / 20, speed, d.scale());
    }

    /** Whether one stands on rock: two blocks under the feet, past a floor or a path. */
    private static boolean rock(LevelChunk chunk, Vec3 feet) {
        GroundMaterial m = GroundMaterial.of(chunk.getBlockState(BlockPos.containing(feet.x, feet.y - 2.5, feet.z)));
        return m == GroundMaterial.STONE || m == GroundMaterial.DEEPSLATE;
    }

    /** Peak ground speed from which roofs give any dust, and all they give, m/s (est.: 1.4 cm/s rattles windows, 4.7 throws things off shelves). */
    private static final double LEAST = .0065, MOST = .04;

    /** How freely roofs and ledges give dust at a ground speed, 0..1. */
    static double freely(double mps) {
        return Math.clamp((mps - LEAST) / (MOST - LEAST), 0, 1);
    }

    /** How readily crumbs come off a ceiling, 0..1: earth, sand and gravel all, rock little, whatever is built or grown none. */
    static double looseness(BlockState s) {
        return switch (GroundMaterial.of(s)) {
            case SAND, GRAVEL, DIRT -> s.is(net.minecraft.world.level.block.Blocks.SANDSTONE) ? .15 : 1;
            case STONE, DEEPSLATE -> .15;
            case null, default -> 0;
        };
    }

    /** Where a thin trickle runs: under a ceiling's crack, off an edge of a roof or a ledge; how much of it. */
    private static final class Leak {
        final double x, y, z, share;
        final BlockState of;
        final BlockPos at;
        /** Ticks until it may let go again. */
        int rest;
        boolean struck;

        Leak(double x, double y, double z, BlockState of, BlockPos at, double share) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.of = of;
            this.at = at;
            this.share = share;
        }
    }

    private final List<Leak> leaks = new ArrayList<>();
    @Nullable private Vec3 leaksAt;
    private boolean leaksUnder;
    /** Roof edges met with so far, and the next row of columns to look through. */
    private int found, row;

    /** Looks for them a little each tick from the flash on: all at once, in the tick of the first push, took 5 ms of it. */
    private void seek(ClientLevel level, Vec3 eye, boolean mine) {
        if (leaksAt == null || leaksUnder != mine || leaksAt.distanceToSqr(eye) > 36) {
            leaksAt = eye;
            leaksUnder = mine;
            leaks.clear();
            found = 0;
            row = -EAVES;
        }
        if (!mine) for (int i = 0; i < ROWS && row <= EAVES; i++) edges(level, leaksAt, row++);
        else for (int i = 0; i < LOOKS && leaks.size() < LEAKS; i++) {
            Leak l = crack(level, leaksAt);
            if (l != null) leaks.add(l);
        }
    }

    /**
     * Pinches of grit out of the cracks and off the eaves, now here, now there, each with a wisp of dust behind it; {@code push}: the ground is struck at this
     * moment, and most of them let go at once.
     */
    private void trickle(ClientLevel level, boolean mine, double shaking, boolean push) {
        if (shaking <= 0) return;
        for (Leak l : leaks) {
            if (push && random.nextDouble() < (mine ? .8 : .5) * l.share) {
                // struck loose: it lets go within a quarter of a second, however lately it did
                l.struck = true;
                l.rest = random.nextInt(5);
            }
            if (--l.rest > 0 || !l.struck && random.nextDouble() >= (mine ? OFTEN_MINE : OFTEN) * shaking * l.share) continue;
            l.struck = false;
            l.rest = 8 + random.nextInt(24);
            pinch(level, l, mine, shaking);
        }
    }

    /** What one crack lets go at once. */
    private void pinch(ClientLevel level, Leak l, boolean mine, double shaking) {
        double some = Fx.density(new Vec3(l.x, l.y, l.z));
        int n = (int) Math.round(some * (mine ? 13 + 26 * shaking * l.share + random.nextInt(8) : 9 + random.nextInt(8)));
        // the grains of a pinch fall down one column of blocks, two at most
        int column = Integer.MIN_VALUE, row = 0;
        double under = 0;
        for (int k = 0; k < n; k++) {
            double x = l.x + .09 * random.nextGaussian(), z = l.z + .09 * random.nextGaussian();
            if (Mth.floor(x) != column || Mth.floor(z) != row) {
                column = Mth.floor(x);
                row = Mth.floor(z);
                under = floor(level, x, l.y, z);
            }
            grit(level, l.of, l.at, x, l.y, z, under, !mine);
        }
        // what lies on a roof goes with the wind that is; no wind comes down a mine
        float big = (mine ? .24f : .34f) + .14f * random.nextFloat();
        Fx.veil(dust(l.of, level, l.at)).size(big, 2.6f * big).life(45 + random.nextInt(35)).alpha((mine ? .26f : .36f) * (.6f + .4f * random.nextFloat())).wind(mine ? 0 : .5f)
                .vel(0, -.07, 0).spawn(level, l.x, l.y - .7 * big, l.z);
    }

    /** Colour of a block's dust: a third its own on a map, the rest grey. Of its full colour brown dust by a torch looked like embers. */
    private static int dust(BlockState s, ClientLevel level, BlockPos at) {
        int c = s.getMapColor(level, at).col, out = 0;
        for (int shift = 0; shift <= 16; shift += 8) out |= (int) (.35 * (c >> shift & 255) + .65 * 175) << shift;
        return out;
    }

    /** A crumb of that block lets go at the place. */
    private void grit(ClientLevel level, BlockState of, BlockPos at, double x, double y, double z, double under, boolean roof) {
        // right before the eye a grain is a sheet of squares
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (Math.hypot(x - eye.x, z - eye.z) < CLOSE) return;
        Minecraft.getInstance().particleEngine.add(new Grit(level, x, y, z, Pebble.of(of), at, under, roof));
    }

    /** Height of the first thing under a place that a crumb falls on. */
    private static double floor(ClientLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(y - .02), Mth.floor(z));
        for (int i = 0; i < 24; i++, m.move(0, -1, 0)) {
            BlockState s = block(level, m);
            if (s == null) break;
            if (!s.getFluidState().isEmpty()) return m.getY();
            var shape = s.getCollisionShape(level, m);
            if (!shape.isEmpty() && m.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) < y) return m.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
        }
        return y - 24;
    }

    @Nullable
    private Leak crack(ClientLevel level, Vec3 eye) {
        BlockPos c = ceiling(level, eye);
        if (c == null) return null;
        BlockState s = level.getBlockState(c);
        if (random.nextDouble() >= looseness(s)) return null;
        return new Leak(c.getX() + random.nextDouble(), c.getY() - .05, c.getZ() + random.nextDouble(), s, c, .4 + .6 * random.nextDouble());
    }

    /** Edges of roofs, eaves and ledges near the eye in the columns {@code dx} east of it, some of them where there are many. */
    private void edges(ClientLevel level, Vec3 eye, int dx) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int x0 = Mth.floor(eye.x), y0 = Mth.floor(eye.y), z0 = Mth.floor(eye.z);
        for (int dz = -EAVES; dz <= EAVES; dz++) {
            LevelChunk c = level.getChunkSource().getChunkNow(x0 + dx >> 4, z0 + dz >> 4);
            if (c == null) continue;
            int top = c.getHeight(Heightmap.Types.MOTION_BLOCKING, x0 + dx & 15, z0 + dz & 15);
            for (int y = Math.min(top, y0 + 10); y >= y0; y--) {
                Leak l = edge(level, m.set(x0 + dx, y, z0 + dz), c.getBlockState(m));
                if (l == null) continue;
                // each of them as likely to be among those that are kept
                int at = found++ < EDGES ? leaks.size() : random.nextInt(found);
                if (at == leaks.size() && at < EDGES) leaks.add(l);
                else if (at < EDGES) leaks.set(at, l);
            }
        }
    }

    /** A block with nothing over it, and nothing beside it or below that on one side: the trickle runs off that side, from the underside where it stands out, else from the top edge. */
    @Nullable
    private Leak edge(ClientLevel level, BlockPos m, BlockState s) {
        if (s.isAir() || !free(level, m.above())) return null;
        GroundMaterial of = GroundMaterial.of(s);
        // most roofs are of stairs and slabs
        if (!(s.is(net.minecraft.tags.BlockTags.STAIRS) || s.is(net.minecraft.tags.BlockTags.SLABS)) && (of == null || !s.isCollisionShapeFullBlock(level, m)) || of == GroundMaterial.SNOW || of == GroundMaterial.WATER || s.is(net.minecraft.tags.BlockTags.LEAVES)) return null;
        var side = net.minecraft.core.Direction.Plane.HORIZONTAL.getRandomDirection(random);
        for (int i = 0; !free(level, m.relative(side)) || !free(level, m.relative(side).below()); side = side.getClockWise()) if (++i == 4) return null;
        double along = random.nextDouble() - .5;
        return new Leak(m.getX() + .5 + .54 * side.getStepX() + along * side.getStepZ(), m.getY() + (free(level, m.below()) ? 0 : .95), m.getZ() + .5 + .54 * side.getStepZ() + along * side.getStepX(), s, m.immutable(),
                .3 + .7 * random.nextDouble());
    }

    @Nullable
    private static BlockState block(ClientLevel level, BlockPos p) {
        LevelChunk c = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
        return c == null ? null : c.getBlockState(p);
    }

    private static boolean free(ClientLevel level, BlockPos p) {
        BlockState s = block(level, p);
        return s != null && s.isAir();
    }

    /** How high grains hop round the player now, 0..1 ({@link GroundTremor#hop}); the pebbles read it. */
    private double hop;
    private int pebbles;

    /** Tiny pebbles of the ground round the feet begin to hop; they were lying there unseen. */
    private void pebbles(ClientLevel level, Vec3 feet, double hz) {
        if (Minecraft.getInstance().options.particles().get() == ParticleStatus.MINIMAL) return;
        for (int i = 0; i < 24 && pebbles < PEBBLES; i++) {
            double r = STONES * Math.sqrt(random.nextDouble()), turn = random.nextDouble() * Mth.TWO_PI, x = feet.x + r * Math.cos(turn), z = feet.z + r * Math.sin(turn);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(feet.y + 1), Mth.floor(z));
            if (!free(level, m)) continue;
            BlockState s = null;
            for (int k = 0; k < 4; k++) {
                s = block(level, m.move(0, -1, 0));
                if (s == null || !s.isAir()) break;
            }
            if (s == null || !s.isFaceSturdy(level, m, net.minecraft.core.Direction.UP) && !s.is(net.minecraft.world.level.block.Blocks.DIRT_PATH) || random.nextDouble() >= Pebble.lying(s)) continue;
            pebbles++;
            Minecraft.getInstance().particleEngine.add(new Pebble(level, x, m.getY() + s.getCollisionShape(level, m).max(net.minecraft.core.Direction.Axis.Y), z, Pebble.of(s), m.immutable(), () -> ClientNuclear.shows(a) ? hop : 0, hz));
        }
    }

    /** A crumb here and there of the very blocks overhead. */
    private void crumbs(ClientLevel level, Vec3 eye, double shaking) {
        if (Minecraft.getInstance().options.particles().get() == ParticleStatus.MINIMAL) return;
        for (int i = 0; i < CRUMBS; i++) {
            BlockPos c = ceiling(level, eye);
            if (c == null) continue;
            BlockState s = level.getBlockState(c);
            double chance = shaking * looseness(s);
            if (random.nextDouble() >= chance) continue;
            double x = c.getX() + random.nextDouble(), y = c.getY() - .02, z = c.getZ() + random.nextDouble();
            grit(level, s, c, x, y, z, floor(level, x, y, z), false);
        }
    }

    /** A ceiling of a dark room near the eye: the first full block over a free place; null: none was hit on. */
    @Nullable
    private BlockPos ceiling(ClientLevel level, Vec3 eye) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        m.set(Mth.floor(eye.x + ROOM * (2 * random.nextDouble() - 1)), Mth.floor(eye.y + random.nextInt(4) - 1), Mth.floor(eye.z + ROOM * (2 * random.nextDouble() - 1)));
        LevelChunk c = level.getChunkSource().getChunkNow(m.getX() >> 4, m.getZ() >> 4);
        if (c == null || !c.getBlockState(m).isAir() || level.getBrightness(LightLayer.SKY, m) > 0) return null;
        for (int i = 0; i < 8; i++) {
            m.move(0, 1, 0);
            BlockState s = c.getBlockState(m);
            if (!s.isAir()) return s.isSolidRender(level, m) ? m.immutable() : null;
        }
        return null;
    }

    /** Water near shivers: drops jump off it. */
    private void drops(ClientLevel level, Vec3 at, double shaking) {
        for (int i = 0; i < LOOKS; i++) {
            if (random.nextDouble() >= shaking) continue;
            double x = at.x + 14 * (2 * random.nextDouble() - 1), z = at.z + 14 * (2 * random.nextDouble() - 1);
            int bx = Mth.floor(x), bz = Mth.floor(z);
            LevelChunk c = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
            if (c == null) continue;
            int top = c.getHeight(Heightmap.Types.MOTION_BLOCKING, bx & 15, bz & 15);
            BlockPos w = new BlockPos(bx, top, bz);
            var fluid = c.getBlockState(w).getFluidState();
            if (!fluid.is(FluidTags.WATER)) continue;
            double y = top + fluid.getHeight(level, w) + .02;
            level.addParticle(random.nextInt(3) == 0 ? ParticleTypes.SPLASH : ParticleTypes.FISHING, x, y, z, 0, .02, 0);
        }
    }

    /** For the sandbox's line and the log. */
    public String describe() {
        return now == null ? "ground still, longest tick " + longest / 1e6 + " ms" : String.format(Locale.ROOT, "ground at %.2f s, %.0f m down: first %.2f s %.2f cm/s, front %.2f s %.2f cm/s, %.1f Hz; felt %.2f and %.2f, hop %.2f; pebbles %d, trickles %d; longest tick %.2f ms", now.age, now.depth,
                now.tremor.firstAt(), 100 * now.tremor.firstMps(), now.tremor.frontAt(), 100 * now.tremor.frontMps(), now.tremor.hz(), now.first, now.wave, hop, pebbles, leaks.size(), longest / 1e6);
    }
}
