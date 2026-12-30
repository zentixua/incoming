package ua.zentix.incoming.client.nuclear;

import ua.zentix.base.api.BlackBody;
import ua.zentix.fire.Fires;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.layer.HeatPass;
import ua.zentix.incoming.client.fx.layer.NukePass;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.world.Kindling;
import ua.zentix.incoming.registry.ModTags;
import ua.zentix.matter.Surroundings;
import ua.zentix.matter.source.Emitter;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Frame firestorm for the effects layer ({@link FireStorm} → {@link NukePass.Frame}): pall slots ({@link NukePall}) have
 * a fire slot (map and parameters for {@code pall.glsl}), storm bounds, and up to four fire whirls per frame. No separate packet:
 * everything follows detonation age; the storm fades where the server is not burning (trust, {@link FireStorm#trust}).
 */
public final class FireStorms {
    /**
     * On-screen fire color (sooty flame), tuned by eye: not a black body — green as at ~1 500 K, blue
     * as at ~2 000 K ({@code BlackBody}); a 1 100 K black body on screen would be 1, 0.26, 0. The glow beneath haze
     * ({@code fireLight} in {@code NukePall.light}) is separate.
     */
    static final float FIRE_R = 1.0f, FIRE_G = 0.42f, FIRE_B = 0.11f;
    /**
     * Flame on city surfaces on screen at night and by day: by day the eye adapts to light, so the same flame is dimmer in the frame
     * (like pall glow, {@code NukePall.light}).
     */
    static final double FLAME_NIGHT = 1.0, FLAME_DAY = 0.6;
    /**
     * Glow from below on smoke and pall at night (per mean flame beneath the point, at ground level: smoke attenuates it above;
     * over continuous fire the smoke bottom is orange, the pall underside dim red, darker over weakly burning
     * districts); by day use {@link #GLOW_DAY} of it (barely visible against the sky).
     */
    static final double GLOW_NIGHT = 3, GLOW_DAY = 0.12;
    /**
     * Smoke extinction at emission 1 (a strong cell at its peak), 1/m, across the cell: visibility about 70 meters; the column near
     * the ground is denser by the ratio of cell width to column width.
     */
    static final double SMOKE_SIGMA_M = 0.07;
    /**
     * Surface flame begins this many blocks from the eye (fades in by one and a half times): closer, the paint patch on blocks is visible,
     * while real vanilla fire burns there if the server ignited it.
     */
    static final float FLAME_NEAR = 96;
    /** Fire-model trust changes smoothly: fraction of the difference per tick (about a second). */
    static final double GATE_RATE = 0.05;

    /** Storm rendering: always on in the game; the client scenario measures pall with and without it ({@link NukePall#firestorm}). */
    static volatile boolean enabled = true;

    private FireStorms() {}

    /**
     * Client tick: fire-model trust approaches comparison with fire in local chunks; which parts of the fire zone are water, ice or snow (from
     * local chunks and terrain-map tiles; unknown areas follow ground zero as resolved at the burst, {@link FireStorm#survey}).
     */
    static void tick(List<ClientNuclear.Active> all) {
        ClientLevel level = Minecraft.getInstance().level;
        for (ClientNuclear.Active a : all) {
            a.storm.putOut(level != null && Fires.outSince(level, a.d.gameTime()));
            double was = a.storm.gate();
            a.storm.gate(was + GATE_RATE * (a.storm.trust() - was));
        }
        long now = BlastTime.ticks();
        if (level != null && gives(now, given)) { given = now; for (ClientNuclear.Active a : all) smoke(a, level.getGameTime() / GIVE_TICKS * GIVE_TICKS); }
        if (level == null || !ClientNuclear.surveys()) return;
        // fuel survey: FireStorm.TICK_BUDGET cells for all storms together in even shares, the youngest first (what one
        // leaves goes to the older); surveyed zones read nothing
        SURVEYS.clear();
        SURVEYS.addAll(all);
        if (SURVEYS.size() > 1) SURVEYS.sort(Comparator.comparingDouble(a -> a.ticks(0)));
        FireStorm.Surface surface = surface(level);
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        int left = FireStorm.TICK_BUDGET;
        long began = System.nanoTime(), time = Math.min(FireStorm.TICK_NANOS, ClientNuclear.left());
        for (int i = 0, n = SURVEYS.size(); i < n; i++) {
            ClientNuclear.Active a = SURVEYS.get(i);
            left -= a.storm.survey(surface, a.water, eye, a.ticks(0), SurveyQueue.share(left, i, n, FireStorm.SURVEY_CELLS),
                    (time - (System.nanoTime() - began)) / (n - i));
        }
        SURVEYS.clear();
    }

    /** The burning cells give their heat and smoke to the air this often, ticks. */
    static final int GIVE_TICKS = 40;
    /** When they last gave, by the air's clock, which the smoke goes by: the world's time is the server's, set a tick on or back, and a piece whose tick was passed over left the storm without smoke for two seconds. */
    private static long given = -GIVE_TICKS;

    /** Whether the next piece is told of at {@code now}, the last having been at {@code given}: as the last one ends; at once by a clock that has begun anew. */
    static boolean gives(long now, long given) { return now >= given + GIVE_TICKS || now < given; }

    /** Heat and smoke of the cells that burn now, to the matter engine: the columns are the air's. {@code piece}: the same for all who look, and far from the next one's, for each column adds its own number. */
    private static void smoke(ClientNuclear.Active a, long piece) {
        FireStorm s = a.storm; double gate = s.gate(); if (!enabled || s.cells() == 0 || gate < .01) return;
        s.refresh(a.ticks(0)); if (s.version() == 0) return;
        long seed = a.d.seed() + piece;
        MatterGame.columns(a.d, give(a.d, s.map(), s.side(), s.cell(), s.whirls(), gate, a.ticks(0) / 20, GIVE_TICKS / 20., seed), seed);
    }

    /** What a storm gives to the air during {@code seconds} s from {@code t} s after the burst, by its map of fires and its whirls. */
    public static List<Emitter> give(Detonation d, float[] map, int side, double cell, List<FireStorm.Whirl> whirls, double gate, double t, double seconds, long seed) {
        List<Emitter> all = NuclearHaze.columns(map, FireStorm.CHANNELS, side, cell, gate, SMOKE_SIGMA_M * FireStorm.UPDRAFT_MS, seconds, seed);
        for (FireStorm.Whirl w : whirls) {
            double strong = gate * w.strength(t) * w.fire(t);
            if (strong > .05) all.add(NuclearHaze.whirl(w.baseX(t) - d.burst().x, w.baseZ(t) - d.burst().z, w.radius(), w.height(), strong, FireStorm.UPDRAFT_MS, seconds, seed + all.size()));
        }
        return all;
    }

    /** Fires across a storm that light the smoke, by their own flames; the engine takes a few dozen lights in all. */
    public static final int LAMPS = 4;
    private static final double[] FLAME = new double[4];

    /** The storms' fires as lights among the matter: from below they light their own smoke and the cloud over it. */
    public static void lamps(Surroundings.Lamps to) {
        if (!enabled) return;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            FireStorm s = a.storm; double gate = s.gate(), t = a.ticks(0) / 20; if (s.cells() == 0 || gate < .01) continue;
            s.refresh(a.ticks(0)); if (s.version() == 0) continue;
            shine(a.d, s.fires(), s.whirls(), gate, t, to);
        }
    }

    /**
     * Light of the storms' fires at the eye (a white wall there, noon 1; {@link HeatPass.Frame#eye}): by it the frame adapts to a burning city as to any other fire,
     * or at night its glow would be as bright as to an eye that sees only the stars. {@code air}: extinction of the air, 1/block.
     */
    public static double eye(Vec3 eye, double air) {
        AT_EYE[0] = 0;
        lamps((x, y, z, r, red, green, blue) -> {
            double d2 = eye.distanceToSqr(x, y, z); AT_EYE[0] += (.2126 * red + .7152 * green + .0722 * blue) * r * r / Math.max(d2, r * r) * Math.exp(-air * Math.sqrt(d2));
        });
        return AT_EYE[0];
    }

    private static final double[] AT_EYE = new double[1];

    /** As much light as flames over the burning ground give: seen from afar, a ball of that area is as bright. */
    public static void shine(Detonation d, List<NuclearHaze.Fire> fires, List<FireStorm.Whirl> whirls, double gate, double t, Surroundings.Lamps to) {
        FirePlume.flameLight(FLAME);
        for (NuclearHaze.Fire f : fires)
            to.at(d.burst().x + f.x(), d.groundY() + .5 * NuclearHaze.FLAMES, d.burst().z + f.z(), Math.sqrt(gate * f.burning() / Math.PI), FLAME[0], FLAME[1], FLAME[2]);
        for (FireStorm.Whirl w : whirls) {
            double strong = gate * w.strength(t) * w.fire(t), r = w.radius() * strong;
            if (strong > .05) to.at(w.baseX(t), d.groundY() + r, w.baseZ(t), r, FLAME[0], FLAME[1], FLAME[2]);
        }
    }

    private static final List<ClientNuclear.Active> SURVEYS = new java.util.ArrayList<>();

    private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();

    /**
     * Client column surface for the fire model ({@link FireStorm.Surface}): top block in a local chunk — water, ice, snow; flash
     * fuel ({@link Kindling#of}) or turf whose biome cures grass ({@link Kindling#cured}); natural ground, rock, plants, foliage and wood
     * of trees hold none, except loose ground that is also building rubble ({@link Kindling#rubble}: {@link FireStorm.Surface#LOOSE});
     * anything else is built (a building lit through its windows); otherwise a terrain-map tile tells land or water
     * ({@link TerrainTiles#wet}).
     */
    static FireStorm.Surface surface(ClientLevel level) {
        return (x, z) -> {
            LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, false);
            if (chunk == null) {
                int w = TerrainTiles.wet(x, z);
                return w < 0 ? FireStorm.Surface.UNKNOWN : w > 0 ? FireStorm.Surface.WET : FireStorm.Surface.LAND;
            }
            int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
            if (y < level.getMinBuildHeight()) return FireStorm.Surface.UNKNOWN;
            BlockState state = chunk.getBlockState(AT.set(x, y, z));
            if (!state.getFluidState().isEmpty() || state.is(BlockTags.ICE) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) return FireStorm.Surface.WET;
            if (Kindling.of(state) != null) return FireStorm.Surface.FUEL;
            // turf, or soil the flash burned it to, carries a grass bed where the biome cures grass
            if (state.is(BlockTags.DIRT) && Kindling.cured(chunk.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z))))
                return FireStorm.Surface.FUEL;
            if (!state.is(BlockTags.DIRT) && !natural(state)) return FireStorm.Surface.FUEL;
            return Kindling.rubble(state) ? FireStorm.Surface.LOOSE : FireStorm.Surface.NONE;
        };
    }

    /** Ground, rock, plants and trees: no building. */
    private static boolean natural(BlockState state) {
        return state.is(ModTags.NUKE_GROUND) || state.is(ModTags.NUKE_PLANTS) || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)
                || state.is(Blocks.MOSS_BLOCK) || state.is(Blocks.SNOW) || state.canBeReplaced();
    }

    /** The two nearest storms' fires on the surfaces, of {@code near}, nearest first; false: none. */
    static boolean frame(List<ClientNuclear.Active> near, Vec3 eye, float partial, float clouds, NukePass.Frame f) {
        int n = 0;
        if (enabled) for (ClientNuclear.Active a : near) if (n < 2 && fires(a, eye, partial, clouds, f.day, n == 0 ? f.fire0 : f.fire1)) n++;
        return n > 0;
    }

    /**
     * Fire glow from below per unit mean flame beneath the point, at ground level (on screen, {@link #GLOW_NIGHT}): fire-model
     * trust {@code gate}, night {@code night} 0..1.
     */
    static double glow(double gate, double night) {
        return gate * GLOW_NIGHT * (GLOW_DAY + (1 - GLOW_DAY) * night);
    }

    /**
     * The storm's map of fires and its numbers ({@code pall.glsl}); false: it does not burn. {@code clouds}: Minecraft's clouds from the eye by y (very high: none);
     * surface flame stays below them, as clouds too are in the world distance.
     */
    private static boolean fires(ClientNuclear.Active a, Vec3 eye, float partial, float clouds, float day, NukePass.Fire fire) {
        FireStorm s = a.storm;
        double ticks = a.ticks(partial);
        s.refresh(ticks);
        double gate = s.gate(), night = 1 - day;
        if (s.half() <= 0 || s.version() == 0 || gate < 0.01) return false;
        Detonation d = a.d;
        Matrix4f m = fire.params.zero();
        m.m00((float) s.half()).m01((float) s.cell()).m02((float) a.pall.hazeTop());
        m.m13((float) glow(gate, night));
        m.m20((float) (gate * (FLAME_DAY + (FLAME_NIGHT - FLAME_DAY) * night))).m22((float) (ticks / 20.0)).m23(FLAME_NEAR);
        m.m30(FIRE_R).m31(FIRE_G).m32(FIRE_B).m33(clouds);
        fire.at.set((float) (d.burst().x - eye.x), (float) (d.groundY() - eye.y), (float) (d.burst().z - eye.z));
        fire.map = s.map();
        fire.side = s.side();
        fire.source = s;
        fire.version = s.version();
        return true;
    }

    /** Scenario line: storm of the first detonation that has one. */
    static String describe() {
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            FireStorm s = a.storm;
            if (s.cells() == 0) continue;
            double seconds = a.ticks(0) / 20.0;
            int live = 0;
            for (FireStorm.Whirl w : s.whirls()) if (w.strength(seconds) > 0) live++;
            return String.format(Locale.ROOT, "strike #%d at %.0f s: %d sources (%.0f-block cells, map %d²), burning %.0f of %.0f, gate %.2f, whirls %d of %d now",
                    a.d.id(), seconds, s.cells(), s.cell(), s.side(), s.burning(), s.total(), s.gate(), live, s.whirls().size());
        }
        return "none";
    }
}
