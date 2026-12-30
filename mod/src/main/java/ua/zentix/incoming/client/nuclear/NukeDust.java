package ua.zentix.incoming.client.nuclear;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.fx.Fragments;
import ua.zentix.incoming.client.fx.NearLitter;
import ua.zentix.incoming.client.fx.particle.Fx;
import ua.zentix.incoming.client.fx.particle.FxBudget;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.ShockAtBody;
import ua.zentix.incoming.nuclear.radiation.Shielding;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Shock-wave dust wall up close. While the wall head is within {@link #NEAR} of the camera, scraps of litter and material torn
 * from the ground fly along its nearby arc. Blocks demolished by the wave (named by the server, {@code S2C.NukeDebris}) break
 * into pieces of their material when the front reaches them, carried by wind behind the front ({@link BlastGust}): leaves, boards,
 * glass, rubble ({@code Fragments}); pulverized material leaves the breach downwind as matter of the engine
 * ({@link MatterGame#breach}). While the wall passes the player, ground litter is carried away from ground zero. Ground dust itself
 * is the engine's ({@link MatterGame#nuclear}).
 */
public final class NukeDust {
    private static final RandomSource RANDOM = RandomSource.create();
    /** Within this many blocks of the camera, the wall head spawns dust and debris (farther particles are hidden by the wall itself). */
    static final double NEAR = 160;
    /** Litter-location spacing along the front arc near the camera, blocks. */
    private static final double STEP = 9;
    /** Maximum litter locations per tick. */
    private static final int MAX_SPOTS = 40;
    /**
     * Ground litter begins at this minimum front pressure (dynamic pressure ~0.1 psi), psi: grass, litter, foliage are
     * light plates ({@code Fragments.Kind.LEAF}) that wind can carry; clods of dirt are too heavy.
     */
    private static final double TEARS_PSI = 1.5;
    /** Litter blows past a body on the ground at most this high over it, blocks, even where the wave lofts no layer (est.: gusts toss leaves over a house's roof). */
    private static final double TOSSED = 20;
    /** The part of the wave's layer it flies in: on film of such a wave bits go low and forward, none over the wall's top. */
    private static final double LOW = .6;
    /** Maximum front speed used for litter, blocks per tick: near ground zero the front travels tens of blocks per tick. */
    private static final double FRONT_SPEED = 4;
    /**
     * Demolished debris: all within this many blocks of the camera; farther away, sparser by distance squared (distant chunks would
     * otherwise occupy every fragment slot before the front reaches nearby ones).
     */
    private static final double DEBRIS_FULL = 48;
    /** Most pieces a block of any material gives. */
    private static final double MOST_PIECES = java.util.Arrays.stream(Fragments.Kind.values()).mapToDouble(k -> k.perBlock).max().orElse(0);
    /** Breach dust within {@link #DEBRIS_FULL}: one streak per cluster in a cell this many blocks wide; beyond — one per chunk. */
    private static final int CELL = 4;
    /**
     * Mineral material ({@link Shielding#material}: soil 1600, stone and brick 2300) starts at this density, kg/m³; metal
     * (7800) starts at {@link #METAL}: only mineral material crumbles into dust, and only masonry, not natural ground ({@link #ground}).
     */
    private static final double MINERAL = 1500, METAL = 7000;
    /** Chunk ruins appeared more than this many ticks after the front: no flying debris, because the wave has already passed. */
    static final int DEBRIS_LATE = 20;
    /**
     * Breach dust, kg per kg of demolished masonry: the mass 5 psi lofts from a square metre of bare soil
     * ({@link DustModel.Surface#debris}) over the 400 kg of a half-brick wall square metre.
     */
    private static final double FINES = DustModel.Surface.REFERENCE.debris() / (0.5 * 400);
    /** Half-size of the dust heap of one broken block, blocks. */
    private static final double R0 = 0.5;
    /** For the scenario line: debris packets, their locations, pieces by material, and dust streaks since the last reset. */
    private static int packets, places, streaks;
    private static final int[] TORN = new int[Fragments.Kind.values().length];

    private NukeDust() {}

    /**
     * Tick: wall head at the camera. Along the front arc within {@link #NEAR} of the camera, where the wave is strong, dark scraps of
     * litter and material torn from the ground surface (turf, litter, foliage) fly. Terrain uses the heightmap of
     * loaded client chunks (under a ceiling, ground-zero height).
     */
    static void front(ClientNuclear.Active a, Vec3 eye) {
        Detonation d = a.d;
        BlastWall.Wall w = a.wall.wall(a.seconds(0));
        if (w.density() < 0.05) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        double ex = eye.x - d.burst().x, ez = eye.z - d.burst().z, l = Math.sqrt(ex * ex + ez * ez), r = w.head();
        if (Math.abs(l - r) > NEAR) return;
        // front arc within NEAR of the camera: half-angle measured from the camera direction
        double half = l < 1 ? Math.PI : Math.acos(Mth.clamp((l * l + r * r - NEAR * NEAR) / (2 * l * r), -1, 1));
        double toward = Math.atan2(ez, ex);
        double ticks = a.ticks(0);
        double speed = Math.min(FRONT_SPEED, d.frontRadius(ticks + 1) - d.frontRadius(ticks));
        // under a ceiling (Nether) the heightmap top is the ceiling: dust at ground-zero height, no surface pieces
        boolean ceiling = level.dimensionType().hasCeiling();
        int floor = level.getMinBuildHeight() + 1;
        int n = Math.min(MAX_SPOTS, (int) Math.round(2 * half * r / STEP * w.density() * Fx.density(eye)));
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            double ang = toward + (RANDOM.nextDouble() * 2 - 1) * half;
            double cos = Math.cos(ang), sin = Math.sin(ang);
            double rr = r - RANDOM.nextDouble() * Math.min(12, w.height() * 0.3);
            double x = d.burst().x + cos * rr, z = d.burst().z + sin * rr;
            // sparser at distance as debris() is: a scrap of a fifth of a block is a pixel from 100 blocks on, and costs as much as one beside the eye
            double away = (x - eye.x) * (x - eye.x) + (z - eye.z) * (z - eye.z);
            if (away > NEAR * NEAR || RANDOM.nextDouble() * away > DEBRIS_FULL * DEBRIS_FULL) continue;
            int bx = Mth.floor(x), bz = Mth.floor(z);
            LevelChunk chunk = level.getChunkSource().getChunk(bx >> 4, bz >> 4, false);
            if (chunk == null) continue;
            // no dust over water: spray there (NukeWater)
            if (!ceiling && NukeWater.water(chunk, bx, bz, m)) continue;
            int top = ceiling ? floor : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, bx & 15, bz & 15) + 1;
            boolean surface = top > floor;
            if (!surface) top = Mth.floor(d.groundY());
            Vec3 at = new Vec3(x, top, z);
            double psi = d.psi(at);
            if (psi < 1) continue;
            double thrown = Detonation.throwSpeed(d.dynamicPressureKpa(at));
            if (RANDOM.nextFloat() < 0.6f) {
                // litter scraps: small, dark, heavy — travel farther than dust and fall
                double u = thrown * (0.4 + 0.7 * RANDOM.nextDouble());
                Fx.flake(false).vel(cos * u, u * (0.2 + 0.4 * RANDOM.nextDouble()), sin * u).size(0.12f, 0.2f).life(30 + RANDOM.nextInt(30))
                        .color(0x2A2420, 0x3A322C).alpha(0.95f).drag(0.97f).gravity(0.05f).collide().wind(0).fadeIn(0).fadeFrom(0.8f).spin(0.3f)
                        .budget(FxBudget.DEBRIS).spawn(level, x, top + 0.5 + RANDOM.nextDouble() * 2, z);
            }
            if (surface && psi >= TEARS_PSI && RANDOM.nextFloat() < 0.5f) {
                // ground-surface material starts at rest and is picked up by wind behind the front
                m.set(bx, top - 1, bz);
                BlockState cover = chunk.getBlockState(m);
                if (litter(cover)) Fragments.torn(level, cover, m, Fragments.Kind.LEAF, x, top + 0.3, z, 0, 0, 0, 0, BlastGust.at(a, at), 0, false);
            }
        }
    }

    static void received() {
        packets++;
    }

    /**
     * Blocks demolished by the wave (server to chunk viewers, {@code S2C.NukeDebris}: sampled locations and total demolished
     * count): each sampled location breaks into initially stationary pieces of its material when reached by the front, then local wind behind
     * the front carries them ({@link BlastGust}); sparser at distance. Pulverized masonry dust forms a downwind
     * streak ({@link MatterGame#breach}): mass accounts for every demolished location represented by the sample.
     */
    static void debris(ClientNuclear.Active a, WaveEvents.Receipt batch, List<S2C.NukeDebris.Piece> pieces) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Detonation d = a.d;
        double weight = batch.packet().weight();
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        // breach dust: clustered by cells near the camera, farther away one per chunk (mass, center and position spread)
        Long2ObjectOpenHashMap<Heap> heaps = null;
        Vec3 b = d.burst();
        double all = Fx.density(eye);
        for (int k = 0, size = pieces.size(); k < size; k++) {
            S2C.NukeDebris.Piece p = pieces.get(k);
            BlockPos pos = p.pos();
            double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
            if (ClientNuclear.DIAG) ClientNuclear.eventTrace(a, batch, d.arrivalTicks(b.distanceTo(new Vec3(x, y, z))), "apply", "debris");
            double dx = x - eye.x, dy = y - eye.y, dz = z - eye.z, dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            // small pieces are invisible at distance: spawn fewer
            double share = all * Fx.away(dist) * Math.min(1, DEBRIS_FULL * DEBRIS_FULL / (dist * dist)), luck = RANDOM.nextDouble();
            places++;
            // a far place mostly gives nothing whatever its material: that is known before the world is asked for it
            if (dist > NEAR && luck >= MOST_PIECES * share) continue;
            TornMatter m = TornMatter.of(level, pos, p.state());
            double expect = m.kind().perBlock * share;
            int n = (int) expect + (luck < expect - (int) expect ? 1 : 0);
            if (n > 0) LOOSE.add(new Loose(a, level, p, m, n, dist));
            if (dist > NEAR || m.kind() != Fragments.Kind.CHUNK) continue;
            // masonry crumbles into dust — stone, brick, concrete; wood, ice and metal do not; natural soil and rock are dust of
            // the pall itself (ground entrainment, DustModel), not debris
            if (m.material() < MINERAL || m.material() >= METAL || m.ground() || m.kg() <= 0) continue;
            long key = dist <= DEBRIS_FULL ? BlockPos.asLong(Math.floorDiv(pos.getX(), CELL), Math.floorDiv(pos.getY(), CELL),
                    Math.floorDiv(pos.getZ(), CELL)) : Long.MIN_VALUE;
            if (heaps == null) heaps = new Long2ObjectOpenHashMap<>();
            Heap h = heaps.get(key);
            if (h == null) heaps.put(key, h = new Heap(p.state()));
            h.add(weight * FINES * m.kg(), x, y, z);
        }
        if (heaps == null) return;
        // the nearest first: MatterGame holds a limit for all packets
        List<Heap> near = new ArrayList<>(heaps.values());
        for (Heap h : near) h.away = eye.distanceToSqr(h.x / h.kg, h.y / h.kg, h.z / h.kg);
        near.sort(Comparator.comparingDouble(h -> h.away));
        for (Heap h : near) {
            Vec3 mid = new Vec3(h.x / h.kg, h.y / h.kg, h.z / h.kg);
            BlastGust g = BlastGust.at(a, mid);
            double way = g.path(g.arrival + g.phase);
            // cluster position spread is its initial size (σ on each axis)
            double size = Math.max(R0, Math.sqrt(Math.max(0, h.squares / h.kg - mid.lengthSqr()) / 3));
            MatterGame.breach(a, h.wall, mid, h.kg, size, g.arrival / 20, g.phase / 20, g.ax * way, g.az * way);
            streaks++;
        }
    }

    /** A torn block whose pieces have not taken off yet. */
    private record Loose(ClientNuclear.Active a, ClientLevel level, S2C.NukeDebris.Piece block, TornMatter of, int pieces, double away) {}

    private static final List<Loose> LOOSE = new ArrayList<>();

    /**
     * The pieces of all that was torn off since the last tick take off, the nearest first. The game's engine takes new particles in only as it ticks, so before that tick is
     * early enough; and a town gives in one frame far more pieces than there are slots: packet by packet most were made, given a wind and driven out again by nearer ones.
     */
    public static void takeOff() {
        if (LOOSE.isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        LOOSE.sort(Comparator.comparingDouble(Loose::away));
        for (Loose l : LOOSE) {
            if (l.level != level) continue;
            // the rest is farther yet
            if (!Fragments.takes(Math.max(0, l.away - JITTER))) break;
            BlockPos pos = l.block.pos();
            double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
            // most places are too far for a piece to be seen, and a wind has its price
            BlastGust gust = BlastGust.at(l.a, new Vec3(x, y, z));
            for (int i = 0; i < l.pieces; i++) {
                if (Fragments.torn(level, l.block.state(), pos, l.of.kind(), x + (RANDOM.nextDouble() - 0.5) * 0.6, y + (RANDOM.nextDouble() - 0.5) * 0.6,
                        z + (RANDOM.nextDouble() - 0.5) * 0.6, 0, 0, 0, 0.25f + 0.35f * RANDOM.nextFloat(), gust, 0, !l.of.ground())) TORN[l.of.kind().ordinal()]++;
            }
        }
        LOOSE.clear();
    }

    /** A piece starts so far from the middle of its block at most, blocks: .3 on each axis. */
    private static final double JITTER = 0.52;

    /** Fines of one breach: their mass, kg, and by it the sums of place and of its square. */
    private static final class Heap {
        final BlockState wall;
        double kg, x, y, z, squares, away;

        Heap(BlockState wall) {
            this.wall = wall;
        }

        void add(double mass, double px, double py, double pz) {
            kg += mass;
            x += mass * px;
            y += mass * py;
            z += mass * pz;
            squares += mass * (px * px + py * py + pz * pz);
        }
    }

    /**
     * Natural ground and rock: soil, sand and sandstone, gravel, clay, stone, deepslate, ores, calcite and terrain dripstone,
     * plateau terracotta, snow (and hay bales, not masonry despite their earthy sound). The wave tears away
     * terrain crests and ledges, but ground dust is pall entrainment ({@code DustModel}: soil lofted by wind behind the front); model debris
     * dust represents clay walls and building plaster, supplied by masonry. Without this, torn hill ledges produced tons
     * of dust streaks with the camera inside ({@code film} scene).
     */
    static boolean ground(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER)
                || s.is(BlockTags.TERRACOTTA) || s.is(BlockTags.SNOW) || s.is(net.neoforged.neoforge.common.Tags.Blocks.SANDSTONE_UNCOLORED_BLOCKS)
                || s.is(net.neoforged.neoforge.common.Tags.Blocks.SANDSTONE_RED_BLOCKS) || s.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)
                || s.is(net.neoforged.neoforge.common.Tags.Blocks.GRAVELS) || s.is(net.minecraft.world.level.block.Blocks.CLAY)
                || s.is(net.minecraft.world.level.block.Blocks.CALCITE) || s.is(net.minecraft.world.level.block.Blocks.DRIPSTONE_BLOCK)
                || s.is(net.minecraft.world.level.block.Blocks.HAY_BLOCK);
    }

    /**
     * Whether top block {@code s} has material wind can tear off: turf, litter, crown foliage — light plates. No pieces from stone, sand,
     * gravel or snow: sand and snow enter the layer as dust and spray (pall), while stone is too heavy for wind.
     */
    private static boolean litter(BlockState s) {
        return s.is(BlockTags.LEAVES) || s.is(BlockTags.DIRT);
    }

    /** Whether the wave carries litter {@code above} blocks over the ground it tore it from, in a lofted layer {@code layer} blocks high: none flies past a viewer high in the air or over the wall. */
    static boolean reaches(double above, double layer) {
        return above <= Math.max(LOW * layer, TOSSED);
    }

    /** The front passed the player's body: what lies and grows around the camera goes off with it at once, by the law of any blast's front ({@link NearLitter}). */
    static void tear(ClientNuclear.Active a, Vec3 body, ShockAtBody shock, double open) {
        BlastGust wind = BlastGust.at(a, body);
        // the wind that carries it is as much weaker as the one that tears it off
        Fragments.Wind inside = open == 1 ? wind : (x, y, z, into) -> {
            wind.at(x, y, z, into);
            for (int i = 0; i < 3; i++) into[i] *= open;
        };
        NearLitter.front(a.d, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), body, shock, inside, open * wind.speed(wind.arrival + 0.01));
    }

    /**
     * One tick of wall passage: ground litter flies away from ground zero.
     */
    static void gust(ClientNuclear.Active a, Vec3 ear, double psi, int age) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Detonation d = a.d;
        boolean ceiling = level.dimensionType().hasCeiling();
        // over water — spray and mist, no ground litter
        boolean wet = !ceiling && NukeWater.waterAround(level, ear.x, ear.z);
        if (ceiling || wet) return;
        // wave wind at the player carries ground litter; by a clock read now: the pieces' own was read before this tick moved the age on
        BlastGust wind = BlastGust.of(a.d, ear, new BlastGust.TickClock(a.d.id(), ClientNuclear::ticked, ClientNuclear::ticksOf));
        double[] air = new double[3];
        wind.at(ear.x, ear.y, ear.z, air);
        Vec3 away = new Vec3(ear.x - d.burst().x, 0, ear.z - d.burst().z);
        away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
        double layer = a.wall.wall(a.seconds(0)).height();
        int n = (int) (Mth.clamp(psi * 12, 12, 90) * (1 - age / 60.0));
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            // spawn upwind and to the sides, fly past
            double along = -14 + RANDOM.nextDouble() * 20, side = (RANDOM.nextDouble() - 0.5) * 30, up = -2 + RANDOM.nextDouble() * 8;
            Vec3 p = ear.add(away.scale(along)).add(-away.z * side, up, away.x * side);
            if (i % 5 == 0) {
                // upwind ground litter — grass, foliage, litter — already travels with the wind and tumbles
                int bx = Mth.floor(p.x), bz = Mth.floor(p.z);
                LevelChunk chunk = level.getChunkSource().getChunk(bx >> 4, bz >> 4, false);
                if (chunk == null) continue;
                m.set(bx, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, bx & 15, bz & 15), bz);
                if (!reaches(p.y - m.getY(), layer)) continue;
                BlockState cover = chunk.getBlockState(m);
                if (litter(cover)) Fragments.torn(level, cover, m, Fragments.Kind.LEAF, p.x, Math.max(p.y, m.getY() + 1.2), p.z, air[0], 0, air[2], 0,
                        wind, 0, false);
            }
        }
    }

    /**
     * Scenario line: debris packets and their locations, pieces by material (rubble, board, glass, leaf), living pieces,
     * and breach-dust streaks since the last reset.
     */
    public static String describe() {
        return String.format(java.util.Locale.ROOT, "debris packets %d, places %d, torn chunk %d board %d pane %d leaf %d (alive %d), dust streaks %d",
                packets, places, TORN[0], TORN[1], TORN[2], TORN[3], Fragments.alive(), streaks);
    }

    static void reset() {
        LOOSE.clear();
        packets = places = streaks = 0;
        java.util.Arrays.fill(TORN, 0);
    }
}
