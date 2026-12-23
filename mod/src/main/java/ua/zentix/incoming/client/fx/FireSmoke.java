package ua.zentix.incoming.client.fx;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.matter.source.Fires;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.far.FarSprites;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.fx.layer.FxLights;
import ua.zentix.incoming.client.fx.smoke.SmokeClock;
import ua.zentix.incoming.grid.SubstationBlock;

import java.util.Locale;

/**
 * The mod's own fires left by strikes: crater fuel ({@link #pool}, {@link #fuel}) and oil from failed substations ({@link #substation}).
 * Their smoke is the matter engine's, a second of it given every {@link #PERIOD} ticks ({@code MatterGame.fire}); here are the sources'
 * strength, flame, light and hot gas. Minecraft block fire is outside this system: it smokes like any game fire (vanilla or the mod
 * managing combustion); this mod draws only its own sources, rather than decorating world fire. Flame size is
 * {@link FirePlume}'s. Nuclear-detonation fires are outside this system: their smoke belongs to
 * the firestorm ({@code FireStorm}).
 */
public final class FireSmoke {
    /** Sources are reassessed every this many ticks. */
    static final int PERIOD = 20;

    /** Burning oil of failed substations by block position ({@link #substation}). */
    private static final Long2ObjectOpenHashMap<FireSmoke> OIL_FIRES = new Long2ObjectOpenHashMap<>();
    /** Explosion crater fuel ({@link #pool}); server sources also keyed by crater ID (state changes, {@link #fuel}). */
    private static final java.util.List<FireSmoke> POOLS = new java.util.ArrayList<>();
    private static final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<FireSmoke> POOL_IDS = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
    /** Burning-crater fuel-fire cells: their fire belongs to crater fuel ({@link FireWatch} does not count it). */
    static final FuelCells FUEL = new FuelCells();

    /**
     * Burning material: heat release and source area per unit source strength (one Minecraft-fire unit is one fire block), soot
     * per joule.
     */
    public record Fuel(double watts, double area, double sootPerJoule) {
        /** Fire of a source of strength {@code units}. */
        FirePlume plume(double units) {
            return new FirePlume(units * watts, Math.sqrt(units * area / Math.PI));
        }
    }

    /**
     * Transformer oil of a failed substation, spilled and burning as a pool (numbers and sources: {@link Fires#OIL_WATTS}). Heat 3.6 MW,
     * Heskestad flame ~4.5 m; a substation transformer holds hundreds of liters, with containment around it: enough oil for hours of
     * burning, so the source burns while the substation is out.
     */
    public static final Fuel OIL = new Fuel(Fires.OIL_WATTS, Fires.OIL_AREA, Fires.OIL_SOOT);
    /** Sources' world: on change (portal), old plumes disappear immediately. */
    private static ClientLevel world;
    private static int clock;
    private static final double[] BB = new double[4];

    /** Burning material. */
    final Fuel fuel;
    /** Crater fuel burning share by source age (null for non-crater sources). */
    @org.jetbrains.annotations.Nullable
    java.util.function.DoubleUnaryOperator burning;
    /** Crater fuel (cells, law, position); null for other sources. */
    @org.jetbrains.annotations.Nullable
    private FuelBurn burn;
    /** Source position, strength (fire blocks or fuel sources), burning start/end (smoke clock, s; end is NaN while burning). */
    double x, y, z, blocks;
    final double start;
    double end = Double.NaN;
    /** When the client learned of a substation's, smoke clock, s. */
    private double told;
    /** Flame and hot gas above the source; flame height, m. */
    FirePlume own;
    double flame;

    private FireSmoke(Fuel fuel, double x, double y, double z, double blocks, double seconds) {
        this.fuel = fuel;
        this.x = x;
        this.y = y;
        this.z = z;
        this.blocks = blocks;
        this.start = seconds;
    }

    /** What a fire gave in its last seconds before the client met it, s, and the part of them given with one strength, s (est.): older smoke has gone with the wind. */
    private static final double COLUMN = 60, COLUMN_PART = 5;

    /**
     * The client has learned of the fire: one found burning has a column already, and all burn on till the next second is given. At once:
     * the engine may be through a joiner's unseen past a moment later, and takes no old matter then.
     */
    private void met(double now) {
        for (double s = Math.min(now - start, COLUMN); s > 1; s -= COLUMN_PART) smoke(burning == null ? 1 : burning.applyAsDouble(now - start - s), Math.min(COLUMN_PART, s), s);
        smoke(burning == null ? 1 : burning.applyAsDouble(now - start), (PERIOD - clock % PERIOD) / 20.0, 0);
    }

    /** {@code seconds} of the fire at the strength {@code share}, begun {@code ago} s ago, to the engine. */
    private void smoke(double share, double seconds, double ago) {
        if (share > 0) ua.zentix.incoming.client.matter.MatterGame.fire(fuel.watts() * share, fuel.sootPerJoule(), Math.sqrt(fuel.area() * Math.max(share, 0.05) / Math.PI), x, y, z, seconds, Math.round(ago * 20));
    }

    /** Flame and hot gas at the source's present strength. */
    private void burn() {
        own = fuel.plume(blocks);
        flame = own.flameHeight();
        // crater fuel burns as the world's fire blocks; the oil's flame is ours alone and stands no higher than a ceiling over it
        if (burning == null && world != null) {
            ClientLevel level = world;
            BlockPos at = BlockPos.containing(x, y, z);
            flame = under(flame, y - at.getY(), up -> level.getBlockState(at.above(up)).isCollisionShapeFullBlock(level, at.above(up)));
        }
    }

    /** Once per client tick: sources every {@link #PERIOD} ticks of a running level ({@code runs}); a new world clears them. */
    public static void tick(ClientLevel level, boolean runs) {
        if (level != world) {
            reset();
            world = level;
        }
        if (!runs || ++clock % PERIOD != 0) return;
        double now = SmokeClock.seconds(0);
        for (var it = OIL_FIRES.long2ObjectEntrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            FireSmoke f = e.getValue();
            BlockPos at = BlockPos.of(e.getLongKey());
            // the news of a fire may come a moment before its block's
            if (now - f.told < 1) continue;
            // client has the chunk: inspect block; restored power or removed substation means oil no longer burns
            if (level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) != null && !SubstationBlock.out(level.getBlockState(at))) {
                f.end = now;
                it.remove();
                continue;
            }
        }
        burnOut(now);
        java.util.List<FireSmoke> burning = new java.util.ArrayList<>(OIL_FIRES.values());
        burning.addAll(POOLS);
        for (FireSmoke f : burning) {
            f.burn();
            f.smoke(f.blocks, 1, 0);
        }
    }

    /**
     * A jump nobody in this dimension saw ({@code CountedJump}), with the smoke clock already moved:
     * the crater fuel burns in place on its strike's clock, which the jump moves too (inside its show S is M), so a fuel spent during the
     * jump ends at once; an oil fire burns on while its substation is out.
     */
    public static void jump() {
        burnOut(SmokeClock.seconds(0));
    }

    /**
     * Crater fuel by its law's age on the grid clock at {@code now}: a spent source ends where its fuel ran out (by the law,
     * or now if put out earlier).
     */
    private static void burnOut(double now) {
        for (var it = POOLS.iterator(); it.hasNext(); ) {
            FireSmoke f = it.next();
            double share = f.burning.applyAsDouble(now - f.start);
            f.blocks = share;
            if (share <= 0 && now > f.start) {
                f.end = f.burn == null ? now : Math.min(now, f.start + f.burn.law().seconds());
                it.remove();
                if (f.burn != null) POOL_IDS.remove(f.burn.id, f);
                columns();
            }
        }
    }

    /**
     * Substation failed ({@code GridEffects.failure}): transformer oil ({@link #OIL}) burns above it while power is out, for {@code age} s
     * already ({@code S2C.SubstationFire}; a recording without it starts the fire where a nearby block's random tick meets it).
     */
    public static void substation(ClientLevel level, BlockPos pos, double age) {
        if (level != world) {
            reset();
            world = level;
        }
        long key = pos.asLong();
        if (OIL_FIRES.containsKey(key)) return;
        double now = SmokeClock.seconds(0);
        FireSmoke f = new FireSmoke(OIL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, now - age);
        f.told = now;
        f.burn();
        if (level != null) f.met(now);
        OIL_FIRES.put(key, f);
    }

    /**
     * Server crater state ({@code S2C.FuelFire}): new crater creates a smoke source ({@link #pool}); existing source moves to
     * where fuel now burns, using the share of cells not extinguished early ({@link FuelBurn#share}). Returns new fuel
     * (for sound), or null if the crater already existed.
     */
    @org.jetbrains.annotations.Nullable
    public static FuelBurn fuel(ClientLevel level, int id, ua.zentix.incoming.nuclear.model.FuelPool law, java.util.List<BlockPos> cells,
                                long smothered, double age) {
        if (level != world) {
            reset();
            world = level;
        }
        FireSmoke known = POOL_IDS.get(id);
        if (known != null && known.burn != null) {
            known.burn.update(cells, smothered);
            Vec3 c = known.burn.centre();
            known.x = c.x;
            known.y = c.y;
            known.z = c.z;
            columns();
            return null;
        }
        FuelBurn burn = new FuelBurn(id, law, cells.size(), cells, smothered);
        POOL_IDS.put(id, pool(level, burn, age));
        return burn;
    }

    /**
     * Crater fuel burns as Minecraft fire on cells (server, {@code warhead/FuelFires}) under {@code burn}, with the law's heat
     * and fuel soot, age-based {@link FuelBurn#share} ({@code age} s already since impact): a client source
     * above the burning cells' centroid; flame lights smoke and world. Cell fire is the blocks themselves; nuclear city fire
     * ({@link FireWatch}) excludes them ({@link FuelCells}).
     */
    static FireSmoke pool(ClientLevel level, FuelBurn burn, double age) {
        if (level != world) {
            reset();
            world = level;
        }
        Vec3 c = burn.centre();
        double now = SmokeClock.seconds(0);
        var law = burn.law;
        Fuel fuel = new Fuel(law.watts(), law.area(), law.fuel().sootYield / law.fuel().heatJPerKg);
        FireSmoke f = new FireSmoke(fuel, c.x, c.y, c.z, 1, now - age);
        f.burning = burn::share;
        f.burn = burn;
        f.burn();
        if (level != null) f.met(now);
        POOLS.add(f);
        columns();
        return f;
    }

    /** Rebuild fuel-cell index ({@link #FUEL}) from burning craters. */
    private static void columns() {
        FUEL.index(POOLS.stream().filter(f -> f.burn != null).map(f -> f.burn.live()).toList());
    }

    /** World change/replay seek: no sources . */
    public static void reset() {
        OIL_FIRES.clear();
        POOLS.clear();
        POOL_IDS.clear();
        FUEL.clear();
        world = null;
    }

    /** All sources: substation oil and crater fuel. */
    static Iterable<FireSmoke> all() {
        return () -> java.util.stream.Stream.concat(OIL_FIRES.values().stream(), POOLS.stream()).iterator();
    }

    /** On-screen source fire (share of white; presentation): surrounding flame light no brighter than it (like fuel pools, {@code FarBlasts}). */
    static final double FLAME_ON_SCREEN = 0.8;

    /**
     * Source flame lights surrounding particles, billows and ribbons ({@link FxLights}): a visible-flame sphere
     * ({@link FirePlume#flameLight}) of half flame-height radius above source, with frame eye adaptation. Without it, only the moon
     * would light smoke above a fire at night.
     */
    public static void lights(FarView view, FxLights lights) {
        if (OIL_FIRES.isEmpty() && POOLS.isEmpty()) return;
        FirePlume.flameLight(BB);
        double m = Math.max(BB[0], Math.max(BB[1], BB[2]));
        Vec3 cam = view.camera();
        for (FireSmoke f : all()) {
            if (!Double.isNaN(f.end)) continue;
            double r = 0.5 * f.flame;
            lights.add(f.x - cam.x, f.y + r - cam.y, f.z - cam.z, r, BB[3] * view.exposure(), FLAME_ON_SCREEN,
                    (float) (BB[0] / m), (float) (BB[1] / m), (float) (BB[2] / m));
        }
    }

    /** A burning source's flame: its middle, radius and colour, a white wall at noon 1. */
    public interface Flame {
        void at(double x, double y, double z, double radius, double r, double g, double b);
    }

    /** The flames that light the matter engine's smoke, by the law that lights the world ({@link #heat}). */
    public static void flames(Flame out) {
        if (OIL_FIRES.isEmpty() && POOLS.isEmpty()) return;
        FirePlume.flameLight(BB);
        for (FireSmoke f : all()) {
            double r = 0.5 * f.flame;
            if (Double.isNaN(f.end) && r > 0) out.at(f.x, f.y + r, f.z, r, BB[0], BB[1], BB[2]);
        }
    }

    /**
     * Fuel-source flame where the world no longer draws it: substation oil has no own fire blocks; Minecraft fire
     * on crater fuel cells fades in fog beyond 0.8 render distance and becomes subpixel, leaving only a gray point 300 m
     * from a 2–3 MW fire at night. Body is baked flame frames, as a point a disk of side-view flame area (Heskestad height × source diameter): the
     * oil's at any distance, crater fuel's beyond 0.8 render distance (nearer, fire blocks themselves supply flame); light/color match flame light on smoke
     * ({@link FirePlume#FLAME_LUMINANCE}, {@link FirePlume#FLAME_COLOR}, with frame eye adaptation); glare/veil at
     * any distance, like fireballs/plumes ({@link FarSprites#flame}). The world draws distant wood fire itself.
     */
    public static void far(FarView view, FarSprites out) {
        if (OIL_FIRES.isEmpty() && POOLS.isEmpty()) return;
        Vec3 cam = view.camera();
        int c = FirePlume.FLAME_COLOR;
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        for (FireSmoke f : (Iterable<FireSmoke>) () -> java.util.stream.Stream.concat(OIL_FIRES.values().stream(), POOLS.stream()).iterator()) {
            if (!Double.isNaN(f.end)) continue;
            if (f.blocks <= 0 || f.flame <= 0) continue;
            // flame from side: Heskestad height (current source strength: fuel uses remaining burning share) × source diameter (oil:
            // all its sources), an equal-area disk at half height
            double area = f.burning == null ? f.blocks * f.fuel.area : f.fuel.area;
            double across = 2 * Math.sqrt(area / Math.PI), radius = Math.sqrt(f.flame * across / Math.PI);
            double dx = f.x - cam.x, dy = f.y + 0.5 * f.flame - cam.y, dz = f.z - cam.z;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz), w = body(f.burning != null, view.farShare(d)), t = view.air(d, dy);
            // glare/veil at any distance, like plume and ball
            double frame = (ua.zentix.incoming.client.fx.smoke.SmokeClock.seconds(0) + f.x * 0.71 + f.z * 0.37) * ua.zentix.incoming.client.fx.layer.FxAtlas.flameFps();
            out.flame(dx, f.y - cam.y, dz, f.flame, across, radius, FirePlume.FLAME_LUMINANCE * view.exposure() * t, t, view.pixel(), r, g, b, w,
                    FLAME_ON_SCREEN, frame, FAR_LIGHT);
        }
    }

    /** Height of a flame that begins {@code from} above its block's foot, cut by the first full block over it, m. */
    static double under(double flame, double from, java.util.function.IntPredicate full) {
        for (int up = 1; up < from + flame; up++) if (full.test(up)) return up - from;
        return flame;
    }

    /** Share of a flame's body that is ours to draw, {@code far} being what the world no longer does: with no fire blocks there is nothing else. */
    static double body(boolean blocks, double far) { return blocks ? far : 1; }

    private static final double[] FAR_LIGHT = new double[5];

    /**
     * Source light/hot gas on the frame world ({@code HeatPass}): hot gas over each burning source (Heskestad
     * column) and flame light from substation oil/crater fuel: Minecraft fire already lights the world with block light (level
     * 15 fades over ~14 blocks, while 2–3 MW fuel flame lights tens of meters around it at night: without own light the night
     * frame is darker than before, FV check); fuel flame light originates at the centroid of its cells on blocks.
     */
    public static void heat(Vec3 eye, ua.zentix.incoming.client.fx.layer.HeatPass.Frame f, double air) {
        if (OIL_FIRES.isEmpty() && POOLS.isEmpty()) return;
        FirePlume.flameLight(BB);
        for (FireSmoke fire : all()) {
            if (!Double.isNaN(fire.end)) continue;
            double dx = fire.x - eye.x, dy = fire.y - eye.y, dz = fire.z - eye.z;
            f.plume(dx, dy, dz, fire.own, 1);
            double r = 0.5 * fire.flame;
            f.light(dx, dy + r, dz, r, BB[0], BB[1], BB[2], air, r);
        }
    }

    /** For the {@code SCENARIO} line: oil/fuel source strength, flame, rise. */
    public static String describe() {
        FireSmoke first = OIL_FIRES.isEmpty() ? null : OIL_FIRES.values().iterator().next();
        String oil = first == null ? "" : String.format(Locale.ROOT, " oil %d (%.1f MW, flame %.1f)", OIL_FIRES.size(), OIL.watts() / 1e6, first.flame);
        if (!POOLS.isEmpty()) {
            FireSmoke p = POOLS.get(POOLS.size() - 1);
            oil += String.format(Locale.ROOT, " pools %d (%.1f MW)", POOLS.size(), p.blocks * p.fuel.watts() / 1e6);
        }
        return oil.isEmpty() ? "fires 0" : "fires" + oil;
    }
}
