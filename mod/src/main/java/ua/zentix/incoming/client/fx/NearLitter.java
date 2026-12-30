package ua.zentix.incoming.client.fx;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BlastLitter;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.LocalLitter;
import ua.zentix.incoming.nuclear.model.ShockAtBody;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.Locale;

/**
 * Litter right by the camera: when a conventional blast front passes the player, all light matter around them (within {@link #REACH} m)
 * shudders at once and flies away from the blast in one breath — grass and turf, canopy leaves, sand, gravel and soil grit,
 * then it hangs, settles and follows normal world wind. The fine dust is the matter engine's wave ({@code MatterGame}). Whether it detaches and how it launches — the model ({@link LocalLitter}:
 * detachment by surface threshold, launch over the positive phase, air displacement u·t₊ — decimetres, settling); what to
 * show — actual nearby blocks (their texture and colour: {@link Fragments}); screen piece count — a sample
 * (<b>presentation:</b> {@link #PER_M2}, at most {@link #MAX} per blast). Area-wide turf detachment ring — {@link FrontLitter},
 * here only the camera foreground, where its samples are sparse.
 * <p>
 * Sites are upward-exposed surfaces in a sphere of {@link #REACH} around the eye ({@link #exposed}), with skylight (the front travels through
 * outdoor air: it does not touch a cave floor beneath the feet): grass at the feet below a canopy and the canopy itself, rather than a roof twenty
 * metres overhead; nearest first.
 * <p>
 * Site surface: loose soil ({@link DustModel.Surface#FIELD}: sand, gravel, dirt, snow), turf, grass and canopy
 * ({@link DustModel.Surface#COVERED}: holds up to 3 m/s), hard ({@link DustModel.Surface#HARD}: no
 * pieces); water — nothing. Canopy and material above the blast see the airborne wave — full dynamic pressure, rather than
 * its ground-aligned fraction.
 * <p>
 * A nuclear front ({@link #front(Detonation, Vec3, Vec3, ShockAtBody, Fragments.Wind, double)}) tears the same matter off by the same law; its wind blows for
 * seconds, so what it tore flies on with that wind past the player instead of settling where it was.
 */
public final class NearLitter {
    /** Reach from the camera, m: foreground (beyond it — {@link FrontLitter} samples). */
    static final double REACH = 16;
    /** Site sampling step, m. */
    static final double STEP = 1;
    /** Pieces per square metre at full detachment fraction (presentation: thousands of real blades and sand grains). */
    static final double PER_M2 = 1.2;
    /** Maximum pieces per blast (presentation; shared cap — {@link Fragments#share}). */
    static final int MAX = 400;
    /** Grass/foliage tuft, m (presentation: smaller is invisible from a few metres; mass per area sets the trajectory). */
    static final float CLUMP_MIN = 0.25f, CLUMP_MAX = 0.5f;
    /** Soil grit, m: gravel grain, soil clod (presentation — a sand grain is invisible). */
    static final float GRAIN_MIN = 0.06f, GRAIN_MAX = 0.12f;
    /**
     * Below this launch speed, a piece moves less than a centimetre per tick — it would simply appear in place (Grad at
     * 200 m has a loose-soil detachment fraction, but no launch): no pieces. Presentation.
     */
    static final double MIN_KICK_MPS = 0.2;
    /** Launch elevation relative to ground, tangent (19–35°): presentation, speed magnitude from the model ({@link FrontLitter#launch}). */
    static final double LIFT_MIN = 0.35, LIFT_MAX = 0.7;
    /** The same for what a nuclear wave's wind takes along (6–22°): it goes past the player, low over the ground. */
    static final double GUST_LIFT_MIN = 0.1, GUST_LIFT_MAX = 0.4;
    /** Grit density, kg/m³ (dry soil clod). */
    static final double GRAIN_DENSITY = 1600;
    /**
     * Real loose soil grain, m (est.) (1–5 mm grit lies on top and is launched by the front): the law's launch and
     * settling belong to it; it is drawn larger ({@link #GRAIN_MIN}…{@link #GRAIN_MAX}, presentation): a 10 cm clod falls at
     * ~50 m/s, and the front barely affects it in milliseconds.
     */
    static final double CRUMB_M = 0.002;
    /** Last emission near the camera (client scenario line). */
    private static String last = "-";

    /** Normal world wind at a piece ({@link ClientAir}): litter launched by the front then settles and follows it. */
    private static final Fragments.Wind AIR = (x, y, z, into) -> {
        into[0] = ClientAir.windX(y);
        into[2] = ClientAir.windZ(y);
        into[1] = Math.hypot(into[0], into[2]);
    };

    private NearLitter() {}

    public static String describe() {
        return last;
    }

    /** Material at the site: law surface and piece material; null — nothing (water, air). */
    record Cover(DustModel.Surface surface, Fragments.Kind kind, BlockState torn, boolean pieces) {}

    /**
     * Site surface from top block {@code cover} and plant above it {@code plant}: grass and flowers — grass tuft;
     * canopy — foliage tuft; turf — grass tuft; loose soil — its block grit; hard — nothing.
     */
    static Cover cover(BlockState cover, BlockState plant) {
        if (!cover.getFluidState().isEmpty()) return null;
        boolean grows = !plant.isAir() && plant.canBeReplaced() && plant.getFluidState().isEmpty();
        if (grows) return new Cover(DustModel.Surface.COVERED, Fragments.Kind.LEAF, plant, true);
        if (cover.is(BlockTags.LEAVES)) return new Cover(DustModel.Surface.COVERED, Fragments.Kind.LEAF, cover, true);
        if (cover.is(Blocks.GRASS_BLOCK)) return new Cover(DustModel.Surface.COVERED, Fragments.Kind.LEAF, Blocks.SHORT_GRASS.defaultBlockState(), true);
        if (FarBlasts.loose(cover)) return new Cover(DustModel.Surface.FIELD, Fragments.Kind.CHUNK, cover, true);
        if (FarBlasts.sod(cover)) return new Cover(DustModel.Surface.COVERED, Fragments.Kind.LEAF, Blocks.SHORT_GRASS.defaultBlockState(), true);
        if (cover.isAir()) return null;
        return new Cover(DustModel.Surface.HARD, Fragments.Kind.CHUNK, cover, false);
    }

    /**
     * Blast front {@code s} from {@code blast} passed the body at {@code body} ({@code bodyArrival} s after blast): litter around the
     * camera if it is at the body (distant projectile camera has its own view, {@code FarBlasts}). An underground blast sends no wave into
     * the air.
     */
    static void front(BlastSource s, Vec3 blast, Vec3 body, double bodyArrival, long seed) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        if (level == null || s.underground() || eye.distanceTo(body) > CAMERA_AT_BODY) return;
        spawn(level, s.chargeKg(), s.surface(), blast, eye, bodyArrival, RandomSource.create(seed ^ 0x5EEDL));
    }

    /**
     * Front of the nuclear burst {@code d} passed the body at {@code body} as {@code shock}: litter around the eye at {@code eye}, if it is at the body, carried by
     * the wave's wind {@code gust}, which starts at {@code speed}, blocks per tick.
     */
    public static void front(Detonation d, Vec3 eye, Vec3 body, ShockAtBody shock, Fragments.Wind gust, double speed) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !(speed > 0) || eye.distanceTo(body) > CAMERA_AT_BODY) return;
        Vec3 burst = d.burst();
        scatter(level, r -> shock.arriving(d.arrivalTicks(r) / 20), new Gust(gust, speed, along(d, body), blows(d, body)), burst, eye, shock.arrivalSeconds(), RandomSource.create(d.seed() ^ 0x5EEDL));
    }

    /** Whether a piece is held up by the strong lift of what is torn off crowns: a crown's own, and all that a wind of seconds takes along. */
    static boolean lofted(boolean crown, boolean carried) {
        return crown || carried;
    }

    /** The part of the front's dynamic pressure that blows along the ground at {@code body}: all of it where the front stands upright. */
    public static double along(Detonation d, Vec3 body) {
        double full = BlastModel.dynamicPressureKpa(d.overpressureKpa(body));
        return full > 0 ? Math.min(1, d.dynamicPressureKpa(body) / full) : 0;
    }

    /**
     * Ticks the wave's wind blows away from the burst at {@code body}. What it took along is past the player by then: behind it the air goes back, and by the law of the
     * wind it would bring every piece to the player's feet again, to lie there for seconds under thick dust, a tenth of the picture to draw and none of it to see.
     */
    static int blows(Detonation d, Vec3 body) {
        return (int) Math.ceil(d.positivePhaseTicks(body.distanceTo(d.burst())));
    }

    /** Wind that goes on behind the front, its first speed, blocks per tick, the part of the front that blows along the ground, and how long it blows, ticks. */
    private record Gust(Fragments.Wind wind, double speed, double along, int lasts) {}

    /** Camera counts as at the body within this distance in blocks (third-person view — up to 4 blocks behind the head). */
    static final double CAMERA_AT_BODY = 6;

    /**
     * Sample sites: {@link #STEP} cells in a circle of {@link #REACH} around the camera, nearest first — piece budget goes
     * to matter at the feet first.
     */
    private static final int[][] COLUMNS = columns();

    private static int[][] columns() {
        int r = (int) Math.ceil(REACH / STEP);
        java.util.List<int[]> out = new java.util.ArrayList<>();
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) if ((i * i + j * j) * STEP * STEP <= REACH * REACH) out.add(new int[]{i, j});
        out.sort(java.util.Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        return out.toArray(new int[0][]);
    }

    /** Open above the block: air or a shapeless plant (grass, flowers) — front passes, detached matter rises. */
    static boolean open(BlockState s) {
        return s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty();
    }

    /**
     * Upward-exposed surfaces of column {@code at}(y), top-down from {@code from} to {@code to}: a block that can support
     * detached matter (neither air nor plant), with air or a plant above. Under a canopy — both the canopy and grass
     * below; under a roof — the roof and the floor of the open space below it.
     */
    static int[] exposed(java.util.function.IntFunction<BlockState> at, int from, int to) {
        int[] out = new int[8];
        int n = 0;
        BlockState above = at.apply(from + 1);
        for (int y = from; y >= to; y--) {
            BlockState s = at.apply(y);
            if (!open(s) && open(above)) {
                if (n == out.length) out = java.util.Arrays.copyOf(out, 2 * n);
                out[n++] = y;
            }
            above = s;
        }
        return java.util.Arrays.copyOf(out, n);
    }

    /** Blocks of one column, asked downwards: its section is looked up once for sixteen. */
    private static final class Column implements java.util.function.IntFunction<BlockState> {
        private final LevelChunk chunk;
        private final int x, z;
        private int at = Integer.MIN_VALUE;
        @Nullable private LevelChunkSection section;

        Column(LevelChunk chunk, int x, int z) {
            this.chunk = chunk;
            this.x = x & 15;
            this.z = z & 15;
        }

        @Override
        public BlockState apply(int y) {
            if (y >> 4 != at) {
                at = y >> 4;
                section = chunk.isOutsideBuildHeight(y) ? null : chunk.getSection(chunk.getSectionIndex(y));
                if (section != null && section.hasOnlyAir()) section = null;
            }
            return section == null ? Blocks.AIR.defaultBlockState() : section.getBlockState(x, y & 15, z);
        }
    }

    /**
     * Real piece body terminal speed in still air, m/s: grass/foliage tuft — from mass per area (size
     * irrelevant); grit — soil grain {@link #CRUMB_M}. The law launches by this speed; flight and settling use the same value
     * ({@link Fragments#torn} with terminal speed): drawn larger, flies as the real body.
     */
    static double terminal(Fragments.Kind kind) {
        return kind == Fragments.Kind.LEAF ? Fragments.terminal(kind, 0, CLUMP_MIN) : Fragments.terminal(kind, GRAIN_DENSITY, CRUMB_M);
    }

    /**
     * Blast front of {@code charge} kg TNT ({@code surface} — on the ground) from {@code blast} passed the body at {@code eye}
     * ({@code bodyArrival} s after blast): surrounding litter on exposed surfaces in a sphere of {@link #REACH} around the eye (chunks
     * the client already has). Each site waits for front arrival there.
     */
    static void spawn(ClientLevel level, double charge, boolean surface, Vec3 blast, Vec3 eye, double bodyArrival, RandomSource rnd) {
        if (!(charge > 0) || !visible(charge, surface, Math.max(0.5, eye.distanceTo(blast) - REACH))) return;
        scatter(level, r -> ShockAtBody.chemical(charge, surface, r), null, blast, eye, bodyArrival, rnd);
    }

    /** Litter by the front {@code front} (of the distance from {@code blast}); {@code gust} — the wind behind it that carries it on; null: only the kick of a short phase. */
    private static void scatter(ClientLevel level, java.util.function.DoubleFunction<ShockAtBody> front, @Nullable Gust gust, Vec3 blast, Vec3 eye, double bodyArrival, RandomSource rnd) {
        int budget = Fragments.share(MAX), born = 0;
        Int2ObjectOpenHashMap<ShockAtBody> shocks = new Int2ObjectOpenHashMap<>();
        Long2ObjectOpenHashMap<LocalLitter.Lift> lifts = new Long2ObjectOpenHashMap<>();
        double groundY = blast.y;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int low = Math.max(level.getMinBuildHeight(), Mth.floor(eye.y - REACH)), high = Mth.floor(eye.y + REACH);
        for (int[] col : COLUMNS) {
            if (born >= budget) break;
            double dx = col[0] * STEP + (rnd.nextDouble() - 0.5) * STEP, dz = col[1] * STEP + (rnd.nextDouble() - 0.5) * STEP;
            double x = eye.x + dx, z = eye.z + dz;
            int bx = Mth.floor(x), bz = Mth.floor(z);
            LevelChunk chunk = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
            if (chunk == null) continue;
            // no exposed sites above the column's highest block (chunk getHeight already returns it)
            int from = Math.min(high, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, bx & 15, bz & 15));
            for (int top : exposed(new Column(chunk, bx, bz), from, low)) {
                double y = top + 1.05;
                if (dx * dx + dz * dz + (y - eye.y) * (y - eye.y) > REACH * REACH) continue;
                // front travels through outdoor air: it does not affect sites without skylight (cave underfoot, enclosed room) —
                // same criterion as the nuclear pall (Minecraft skylight — site's connection to the sky, OpenAir)
                if (level.getBrightness(LightLayer.SKY, m.set(bx, top + 1, bz)) <= 0) continue;
                BlockState coverState = chunk.getBlockState(m.set(bx, top, bz)), plant = chunk.getBlockState(m.set(bx, top + 1, bz));
                Cover c = cover(coverState, plant);
                if (c == null) continue;
                boolean crown = c.torn == coverState && coverState.is(BlockTags.LEAVES);
                double ground = Math.hypot(x - blast.x, z - blast.z), slant = Math.hypot(ground, y - blast.y);
                // canopy and material above the blast see the airborne wave
                double along = crown || y > groundY + 2 ? 1 : gust != null ? gust.along : BlastLitter.along(ground, slant);
                // law once per distance and dynamic-pressure fraction step (loose-soil entrainment integral ~6 μs per site, with up to
                // a thousand sites per blast): ShockAtBody depends only on distance, tuft and grit on material, rather than size
                int ri = (int) Math.round(slant / SLANT_STEP), ai = (int) Math.round(along / ALONG_STEP);
                // a nuclear front is as strong all round the eye, it only comes later ({@link ShockAtBody#arriving}): one law for it, not one for every step of distance
                long key = ((long) (gust != null ? 0 : ri) << 16) | ((long) ai << 8) | ((long) surfaceIndex(c.surface) << 1) | (c.kind == Fragments.Kind.LEAF ? 1 : 0);
                ShockAtBody shock = shocks.get(ri);
                if (shock == null) shocks.put(ri, shock = front.apply(ri * SLANT_STEP));
                LocalLitter.Lift lift = lifts.get(key);
                if (lift == null) lifts.put(key, lift = LocalLitter.lift(shock, c.surface, ai * ALONG_STEP, terminal(c.kind)));
                int delay = Math.max(0, (int) Math.ceil(20 * (shock.arrivalSeconds() - bodyArrival)));
                if (delay > Fragments.DELAY_MAX) continue;
                double ox = ground > 1e-6 ? (x - blast.x) / ground : 0, oz = ground > 1e-6 ? (z - blast.z) / ground : 0;
                // pieces: detachment fraction × sample per site area (fractional part selected randomly)
                double want = lift.releaseShare() * PER_M2 * STEP * STEP;
                int n = (int) want + (rnd.nextDouble() < want - (int) want ? 1 : 0);
                if (c.pieces && (gust == null ? pieces(lift) : lift.releaseShare() > 0)) {
                    // model launch (its upward fraction is near-ground turbulence, 0.1) rotated up to 19–35° from the ground, same speed
                    // magnitude: presentation (as for FrontLitter), “hopping” makes detachment visible nearby
                    double speed = gust == null ? Math.hypot(lift.horizontalMps(), lift.verticalMps()) / 20 : gust.speed;
                    double flat = gust == null ? LIFT_MIN : GUST_LIFT_MIN, steep = gust == null ? LIFT_MAX : GUST_LIFT_MAX;
                    BlockPos from0 = new BlockPos(bx, c.torn == plant ? top + 1 : top, bz);
                    for (int k = 0; k < n && born < budget; k++) {
                        double[] kick = FrontLitter.launch(speed, flat + (steep - flat) * rnd.nextDouble());
                        float size = c.kind == Fragments.Kind.LEAF ? CLUMP_MIN + (CLUMP_MAX - CLUMP_MIN) * rnd.nextFloat()
                                : GRAIN_MIN + (GRAIN_MAX - GRAIN_MIN) * rnd.nextFloat();
                        // drawn larger, flies and settles as the law's real body
                        // in a lasting wind the ground's own eddies would let it touch the turf within a tick and stay there: it is lofted as what is torn off
                        // crowns is, and goes past the player (presentation)
                        if (Fragments.torn(level, c.torn, from0, c.kind, x + (rnd.nextDouble() - 0.5) * STEP, y, z + (rnd.nextDouble() - 0.5) * STEP,
                                ox * kick[0], kick[1], oz * kick[0], size, lift.settlingMps(), gust == null ? AIR : gust.wind, delay, lofted(crown, gust != null), gust == null ? Fragments.LIFE_MAX : gust.lasts)) born++;
                    }
                }
            }
        }
        last = String.format(Locale.ROOT, "near litter pieces %d", born);
    }

    /**
     * Blast distance step, m, and ground-aligned dynamic-pressure fraction step for a single law calculation: over 0.25 m, front
     * pressure changes by ~5 % at 10 m and tenths of a percent at hundreds of metres, while piece sites already vary within a metre
     * cell. A salvo of 8 Shaheds over sand would compute the law for every column — ~7 ms per blast on the impact tick.
     */
    static final double SLANT_STEP = 0.25, ALONG_STEP = 0.05;

    /** Surface index for the law key. */
    private static int surfaceIndex(DustModel.Surface s) {
        return s == DustModel.Surface.FIELD ? 0 : s == DustModel.Surface.COVERED ? 1 : 2;
    }

    /**
     * Whether the front lifts any visible matter where strongest in the circle — {@code slant} m from the blast (on loose
     * soil and grass): if not, it lifts nothing farther away, so columns are not scanned (Grad at 200 m has detachment
     * fraction but no launch).
     */
    static boolean visible(double charge, boolean surface, double slant) {
        ShockAtBody shock = ShockAtBody.chemical(charge, surface, slant);
        LocalLitter.Lift loose = LocalLitter.lift(shock, DustModel.Surface.FIELD, 1, terminal(Fragments.Kind.CHUNK));
        LocalLitter.Lift grass = LocalLitter.lift(shock, DustModel.Surface.COVERED, 1, terminal(Fragments.Kind.LEAF));
        return pieces(loose) || pieces(grass);
    }

    /** Pieces are visible only if launched ({@link #MIN_KICK_MPS}) and detached. */
    static boolean pieces(LocalLitter.Lift lift) {
        return lift.releaseShare() > 0 && Math.hypot(lift.horizontalMps(), lift.verticalMps()) >= MIN_KICK_MPS;
    }
}
