package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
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
import ua.zentix.base.api.DustTop;
import ua.zentix.incoming.client.fx.CameraShake;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.client.matter.OurLand;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Shed;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.GroundTremor;
import ua.zentix.incoming.warhead.GroundMaterial;
import ua.zentix.matter.source.Emitter;
import ua.zentix.scene.Scene;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The ground under the player before the wave of one detonation comes, and as it passes ({@link GroundTremor}): the camera trembles a little, a low film of dust
 * stands up off dry ground, water near shivers; in a mine crumbs and dust fall from the ceilings. All of it is this client's picture: no block changes, nothing is
 * asked of the server, and only chunks the client has are read. Whoever makes the sound of the ground asks {@link #now}.
 */
public final class GroundTremble {
    /**
     * The ground at the player now.
     *
     * @param tremor the two pushes: when each comes, how strong, how fast it swings (s of the detonation's age, m/s, Hz)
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
    private static final int LOOKS = 48, CRUMBS = 160;
    /** Trickles at once, grains a tick each gives at full strength, and how far round the eye roof edges are looked for, blocks. */
    private static final int LEAKS = 34;
    private static final int EAVES = 13;
    private static final double TRICKLE = 9, TRICKLE_MINE = 7;
    /** Pebbles in all and how far round the feet, blocks. */
    private static final int PEBBLES = 110;
    private static final double STONES = 5;
    /** Patches of the film and how far round the eye they lie, blocks; threads out of the ceilings at most. */
    private static final int PATCHES = 28, THREADS = 7;
    private static final double ROUND = 44, PATCH = 6;

    private final ClientNuclear.Active a;
    private final RandomSource random;
    @Nullable private Now now;
    private double before = Double.NaN;
    private boolean shed;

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
        GroundTremor g = tremor(a.d, mine ? new Vec3(feet.x, top, feet.z) : feet, depth, rock(chunk, feet));
        double last = before;
        before = t;
        if (t > g.end() || GroundTremor.felt(Math.max(g.firstMps(), g.frontMps())) <= 0) return;
        double first = GroundTremor.felt(g.first(t)), wave = GroundTremor.felt(g.wave(t));
        now = new Now(g, t, depth, first, wave, mine ? 0 : Math.clamp((g.mps(t) - .014) / .033, 0, 1));
        // a paused replay ticks on at one age: nothing new shakes, and grains would only pile up
        if (t < g.firstAt() || !(t > last)) return;
        // the ground shakes who stands on it, or sits in what stands on it; a craft in the air stands on none
        boolean feels = (CameraShake.standing(p) || p.isPassenger() && p.getVehicle().onGround()) && grounded(chunk, feet);
        if (feels) {
            if (last < g.firstAt()) CameraShake.ground(GroundTremor.felt(g.firstMps()), 1 / g.hz() + BODY, 20 * (t - g.firstAt()), true, a.d.seed());
            CameraShake.tremble(wave);
        }
        double shaking = mine ? Math.max(first, wave) : Shed.freely(g.mps(t));
        // what falls and rises is seen from the player's own eyes
        if (mc.gameRenderer.getMainCamera().getPosition().distanceTo(eye) > NEAR) return;
        if (!shed) {
            shed = true;
            MatterGame.shed(a, mine ? feet : new Vec3(feet.x, top, feet.z), mine ? threads(level, g, eye, feet) : film(level, g, new Vec3(feet.x, top, feet.z)));
        }
        // of several bursts at once the one that shakes most is seen
        for (ClientNuclear.Active o : ClientNuclear.detonations())
            if (o != a && o.tremble.now != null && Math.max(o.tremble.now.first, o.tremble.now.wave) > Math.max(first, wave)) return;
        trickle(level, eye, mine, shaking);
        if (mine) crumbs(level, eye, shaking);
        else drops(level, feet, Math.max(first, wave));
        hop = g.hop(t);
        if (hop > 0) pebbles(level, feet, g.hz());
    }

    /** After the front, s: the slowest ground (tens of Mt) is still by then. */
    private static final double PAST = 30;

    /** The world's own ground is under the feet, not a craft's deck. */
    private static boolean grounded(LevelChunk chunk, Vec3 feet) {
        for (double down = .1; down < 3; down++) if (!chunk.getBlockState(BlockPos.containing(feet.x, feet.y - down, feet.z)).isAir()) return true;
        return false;
    }

    /** The body goes on swaying so long after a jolt, s ({@code GroundShake.BODY_RING_S}). */
    private static final double BODY = .4;
    /** A camera within so many blocks of the head is the player's own. */
    private static final double NEAR = 6;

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

    private List<Emitter> film(ClientLevel level, GroundTremor g, Vec3 at) {
        List<Emitter> out = new ArrayList<>();
        if (!Shed.outside(g) || Scene.soaked(level, at)) return out;
        for (int i = 0; i < PATCHES; i++) {
            // even over the circle, thrown about a little
            double r = ROUND * Math.sqrt((i + random.nextDouble()) / PATCHES), turn = i * 2.39996 + random.nextDouble() * .5;
            int x = Mth.floor(at.x + r * Math.cos(turn)), z = Mth.floor(at.z + r * Math.sin(turn));
            LevelChunk c = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (c == null) continue;
            int top = DustTop.top(c, x, z);
            Emitter e = Shed.film(g, OurLand.ground(c.getBlockState(new BlockPos(x, top, z))), x + .5 - at.x, top + 1 - at.y, z + .5 - at.z, PATCH, random.nextLong());
            if (e != null) out.add(e);
        }
        return out;
    }

    private List<Emitter> threads(ClientLevel level, GroundTremor g, Vec3 eye, Vec3 at) {
        List<Emitter> out = new ArrayList<>();
        for (int i = 0; i < 10 * LOOKS && out.size() < THREADS; i++) {
            BlockPos c = ceiling(level, eye);
            if (c == null) continue;
            BlockState s = level.getBlockState(c);
            // loose ceilings give the threads, a rock one now and then
            if (random.nextDouble() > looseness(s)) continue;
            Emitter e = Shed.thread(g, OurLand.ground(s), c.getX() + random.nextDouble() - at.x, c.getY() - .05 - at.y, c.getZ() + random.nextDouble() - at.z, 2, random.nextLong());
            if (e != null) out.add(e);
        }
        return out;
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
    private record Leak(double x, double y, double z, BlockState of, double share) {}

    private final List<Leak> leaks = new ArrayList<>();
    @Nullable private Vec3 leaksAt;

    /** Dust runs from the same places as long as the ground shakes: a trickle, not a shower. */
    private void trickle(ClientLevel level, Vec3 eye, boolean mine, double shaking) {
        if (shaking <= 0) return;
        if (leaksAt == null || leaksAt.distanceToSqr(eye) > 36 || leaks.isEmpty() && random.nextInt(10) == 0) {
            leaksAt = eye;
            leaks.clear();
            if (mine) for (int i = 0; i < 10 * LOOKS && leaks.size() < LEAKS; i++) {
                Leak l = crack(level, eye);
                if (l != null) leaks.add(l);
            }
            else edges(level, eye);
        }
        for (Leak l : leaks) {
            double grains = (mine ? TRICKLE_MINE : TRICKLE) * shaking * l.share;
            for (int i = (int) grains + (random.nextDouble() < grains - (int) grains ? 1 : 0); i > 0; i--)
                grain(ParticleTypes.FALLING_DUST, mine ? .3 : .5, l.of, l.x + .05 * random.nextGaussian(), l.y - .3 * random.nextDouble(), l.z + .05 * random.nextGaussian());
        }
    }

    @Nullable
    private Leak crack(ClientLevel level, Vec3 eye) {
        BlockPos c = ceiling(level, eye);
        if (c == null) return null;
        BlockState s = level.getBlockState(c);
        if (random.nextDouble() >= looseness(s)) return null;
        return new Leak(c.getX() + random.nextDouble(), c.getY() - .05, c.getZ() + random.nextDouble(), s, .4 + .6 * random.nextDouble());
    }

    /** Edges of roofs, eaves and ledges near the eye, some of them where there are many; looked for once, as the ground begins to shake. */
    private void edges(ClientLevel level, Vec3 eye) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int found = 0, x0 = Mth.floor(eye.x), y0 = Mth.floor(eye.y), z0 = Mth.floor(eye.z);
        for (int dx = -EAVES; dx <= EAVES; dx++) for (int dz = -EAVES; dz <= EAVES; dz++) {
            LevelChunk c = level.getChunkSource().getChunkNow(x0 + dx >> 4, z0 + dz >> 4);
            if (c == null) continue;
            int top = c.getHeight(Heightmap.Types.MOTION_BLOCKING, x0 + dx & 15, z0 + dz & 15);
            for (int y = Math.min(top, y0 + 10); y >= y0; y--) {
                Leak l = edge(level, m.set(x0 + dx, y, z0 + dz), c.getBlockState(m));
                if (l == null) continue;
                // each of them as likely to be among those that are kept
                int at = found++ < LEAKS ? leaks.size() : random.nextInt(found);
                if (at == leaks.size() && at < LEAKS) leaks.add(l);
                else if (at < LEAKS) leaks.set(at, l);
            }
        }
    }

    /** A block with nothing over it, and nothing beside it or below that on one side: the trickle runs off that side, from the underside where it stands out, else from the top edge. */
    @Nullable
    private Leak edge(ClientLevel level, BlockPos m, BlockState s) {
        if (s.isAir() || !s.isCollisionShapeFullBlock(level, m) || !free(level, m.above())) return null;
        GroundMaterial of = GroundMaterial.of(s);
        if (of == null || of == GroundMaterial.SNOW || of == GroundMaterial.WATER || s.is(net.minecraft.tags.BlockTags.LEAVES)) return null;
        var side = net.minecraft.core.Direction.Plane.HORIZONTAL.getRandomDirection(random);
        BlockPos out = m.relative(side);
        if (!free(level, out) || !free(level, out.below())) return null;
        double along = random.nextDouble() - .5;
        return new Leak(m.getX() + .5 + .54 * side.getStepX() + along * side.getStepZ(), m.getY() + (free(level, m.below()) ? 0 : .95), m.getZ() + .5 + .54 * side.getStepZ() + along * side.getStepX(), s,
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
        for (int i = 0; i < 12 && pebbles < PEBBLES; i++) {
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

    /** One of the game's own grains of that block, at {@code least} of the size it makes them and a little over: a trickle, not flakes. */
    private void grain(net.minecraft.core.particles.ParticleType<BlockParticleOption> kind, double least, BlockState of, double x, double y, double z) {
        // the game's own setting, which its engine asks only on another way in
        var some = Minecraft.getInstance().options.particles().get();
        if (some == ParticleStatus.MINIMAL || some == ParticleStatus.DECREASED && random.nextInt(3) == 0) return;
        var p = Minecraft.getInstance().particleEngine.createParticle(new BlockParticleOption(kind, of), x, y, z, 0, 0, 0);
        if (p != null) p.scale((float) (least + .35 * random.nextDouble() * random.nextDouble()));
    }

    /** Crumbs and dust of the very blocks overhead. */
    private void crumbs(ClientLevel level, Vec3 eye, double shaking) {
        for (int i = 0; i < CRUMBS; i++) {
            BlockPos c = ceiling(level, eye);
            if (c == null) continue;
            BlockState s = level.getBlockState(c);
            double chance = shaking * looseness(s);
            if (random.nextDouble() >= chance) continue;
            double x = c.getX() + random.nextDouble(), y = c.getY() - .05, z = c.getZ() + random.nextDouble();
            grain(random.nextInt(3) == 0 ? ParticleTypes.BLOCK : ParticleTypes.FALLING_DUST, .3, s, x, y, z);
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
