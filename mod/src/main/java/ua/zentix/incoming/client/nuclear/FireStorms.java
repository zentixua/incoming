package ua.zentix.incoming.client.nuclear;

import ua.zentix.base.api.BlackBody;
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
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.zentix.incoming.client.fx.layer.PallPass;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.world.Kindling;
import ua.zentix.incoming.registry.ModTags;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Frame firestorm for the effects layer ({@link FireStorm} → {@link PallPass.Frame}): pall slots ({@link NukePall}) have
 * a fire slot (map and parameters for {@code pall.glsl}), storm bounds, and up to four fire whirls per frame. No separate packet:
 * everything follows detonation age; the storm fades where the server is not burning (trust, {@link FireStorm#trust}).
 */
final class FireStorms {
    /**
     * On-screen fire color (sooty flame), tuned by eye: not a black body — green as at ~1 500 K, blue
     * as at ~2 000 K ({@code BlackBody}); a 1 100 K black body on screen would be 1, 0.26, 0. Fire colors in the pall
     * ({@code FIRE} in {@code fx_pall.glsl} and {@code NukePall.FIRE}, ~2 100 K), the whirl ({@code WHIRL_FIRE}) and fire glow
     * beneath haze ({@code fireLight} in {@code NukePall.light}) are separate.
     */
    static final float FIRE_R = 1.0f, FIRE_G = 0.42f, FIRE_B = 0.11f;
    /**
     * Flame on city surfaces on screen at night and by day: by day the eye adapts to light, so the same flame is dimmer in the frame
     * (like pall glow, {@code NukePall.light}).
     */
    static final double FLAME_NIGHT = 1.0, FLAME_DAY = 0.6;
    /**
     * Glow from below on smoke and pall at night (per mean flame beneath the point, at ground level: smoke attenuates it above — {@code storm} in
     * {@code fx_pall.glsl}; over continuous fire the smoke bottom is orange, the pall underside dim red, darker over weakly burning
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
    /** Whirl leans downwind: fraction of column drift at height. */
    static final double WHIRL_LEAN = 0.3;
    /** Fire-model trust changes smoothly: fraction of the difference per tick (about a second). */
    static final double GATE_RATE = 0.05;
    /** Maximum whirls per frame (one per matrix column). */
    static final int WHIRLS = 4;

    /** Frustum planes used to cull whirls: all except the far plane (as for the pall). */
    private static final int SIDES_AND_NEAR = FrustumIntersection.PLANE_MASK_NX | FrustumIntersection.PLANE_MASK_PX
            | FrustumIntersection.PLANE_MASK_NY | FrustumIntersection.PLANE_MASK_PY | FrustumIntersection.PLANE_MASK_NZ;
    private static final Vector3f LO = new Vector3f(), HI = new Vector3f();
    private static final int CANDIDATES = 8;
    private static final double[] DIST = new double[CANDIDATES];
    private static final int[] SLOT = new int[CANDIDATES], INDEX = new int[CANDIDATES];
    private static final float[][] POS = new float[CANDIDATES][4], SHAPE = new float[CANDIDATES][4], LEAN = new float[CANDIDATES][4];
    /** Whirls in the previous frame (for the scenario line). */
    private static int lastWhirls;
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
            double was = a.storm.gate();
            a.storm.gate(was + GATE_RATE * (a.storm.trust() - was));
        }
        if (level != null && level.getGameTime() % GIVE_TICKS == 0) for (ClientNuclear.Active a : all) smoke(a, level.getGameTime());
        if (level == null) return;
        // fuel survey: FireStorm.TICK_BUDGET cells for all storms together in even shares, the youngest first (what one
        // leaves goes to the older); surveyed zones read nothing
        SURVEYS.clear();
        SURVEYS.addAll(all);
        if (SURVEYS.size() > 1) SURVEYS.sort(Comparator.comparingDouble(a -> a.ticks(0)));
        FireStorm.Surface surface = surface(level);
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        int left = FireStorm.TICK_BUDGET;
        for (int i = 0, n = SURVEYS.size(); i < n; i++) {
            ClientNuclear.Active a = SURVEYS.get(i);
            left -= a.storm.survey(surface, a.water, eye, a.ticks(0), SurveyQueue.share(left, i, n, FireStorm.SURVEY_CELLS));
        }
        SURVEYS.clear();
    }

    /** The burning cells give their heat and smoke to the air this often, ticks. */
    private static final int GIVE_TICKS = 40;

    /** Heat and smoke of the cells that burn now, to the matter engine: the columns are the air's. */
    private static void smoke(ClientNuclear.Active a, long time) {
        FireStorm s = a.storm; double gate = s.gate(); if (!enabled || s.cells() == 0 || gate < .01) return;
        s.refresh(a.ticks(0)); if (s.version() == 0) return;
        MatterGame.columns(a.d, s.map(), FireStorm.CHANNELS, s.side(), s.cell(), gate, SMOKE_SIGMA_M * FireStorm.UPDRAFT_MS, GIVE_TICKS / 20., a.d.seed() + time);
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

    /**
     * Frame storm: fire slots for {@code k} pall slots ({@code slotted}, after frame light — {@code f.sun}), bounds and
     * whirls. Pall bounds grow to contain the storm: drifting columns and whirls are inside them.
     */
    static void frame(ClientNuclear.Active[] slotted, int k, Vec3 eye, float partial, FrustumIntersection frustum, float clouds, PallPass.Frame f) {
        f.fire0.clear();
        f.fire1.clear();
        f.fireMin.set(Float.MAX_VALUE);
        f.fireMax.set(-Float.MAX_VALUE);
        f.whirlPos.zero();
        f.whirlShape.zero();
        f.whirlLean.zero();
        if (!enabled) {
            lastWhirls = 0;
            return;
        }
        for (int j = 0; j < k; j++) slot(slotted[j], j, eye, partial, clouds, f);
        lastWhirls = whirls(slotted, k, eye, partial, frustum, f);
    }

    /**
     * Fire glow from below per unit mean flame beneath the point, at ground level (on screen, {@link #GLOW_NIGHT}): fire-model
     * trust {@code gate}, night {@code night} 0..1. For pall ({@code storm}) and mushrooms ({@code MushroomField#fire}).
     */
    static double glow(double gate, double night) {
        return gate * GLOW_NIGHT * (GLOW_DAY + (1 - GLOW_DAY) * night);
    }

    /**
     * Fire slot {@code k}: detonation storm parameters ({@code pall.glsl}), fire map, bounds. {@code clouds} is Minecraft cloud
     * y relative to the eye (very high if absent): surface flame stays below them — clouds also appear in world distance.
     */
    private static void slot(ClientNuclear.Active a, int k, Vec3 eye, float partial, float clouds, PallPass.Frame f) {
        FireStorm s = a.storm;
        double ticks = a.ticks(partial);
        s.refresh(ticks);
        double gate = s.gate();
        if (s.half() <= 0 || s.version() == 0 || gate < 0.01) return;
        Detonation d = a.d;
        double night = 1 - f.sun.w;
        // column drift: wind relative to smoke rise
        double u = d.blocks(d.windSpeed()), w = d.blocks(FireStorm.UPDRAFT_MS);
        double bx = Math.cos(d.windDir()) * u / w, bz = Math.sin(d.windDir()) * u / w;
        double top = a.pall.hazeTop(), hb = d.blocks(FireStorm.BEND_HEIGHT), half = s.half(), cell = s.cell();
        PallPass.Fire fire = k == 0 ? f.fire0 : f.fire1;
        Matrix4f m = fire.params;
        m.m00((float) half).m01((float) cell).m02((float) top).m03((float) hb);
        m.m10((float) bx).m11((float) bz).m12((float) w).m13((float) glow(gate, night));
        m.m20((float) (gate * (FLAME_DAY + (FLAME_NIGHT - FLAME_DAY) * night))).m21((float) (SMOKE_SIGMA_M / d.scale()))
                .m22((float) (ticks / 20.0)).m23(FLAME_NEAR);
        m.m30(FIRE_R).m31(FIRE_G).m32(FIRE_B).m33(clouds);
        fire.map = s.map();
        fire.side = s.side();
        fire.source = s;
        fire.version = s.version();
        // bounds: map, downwind columns, lowlands below ground zero
        double bend = FireStorm.bend(top, hb), r = half + FireStorm.width(top, cell);
        float cx = (float) (d.burst().x - eye.x), cz = (float) (d.burst().z - eye.z), ground = (float) (d.groundY() - eye.y);
        float ox = (float) (bx * bend), oz = (float) (bz * bend);
        LO.set((float) (cx - r + Math.min(0, ox)), ground - 40, (float) (cz - r + Math.min(0, oz)));
        HI.set((float) (cx + r + Math.max(0, ox)), (float) (ground + top), (float) (cz + r + Math.max(0, oz)));
        grow(f, LO, HI);
    }

    /** Frame whirls: active, in the frustum, nearest to the eye — up to {@link #WHIRLS}; returns their count. */
    private static int whirls(ClientNuclear.Active[] slotted, int k, Vec3 eye, float partial, FrustumIntersection frustum, PallPass.Frame f) {
        int n = 0;
        for (int j = 0; j < k; j++) {
            PallPass.Fire fire = j == 0 ? f.fire0 : f.fire1;
            if (fire.params.m00() <= 0) continue;
            ClientNuclear.Active a = slotted[j];
            double seconds = a.ticks(partial) / 20.0, clock = a.clockSeconds(partial), gate = a.storm.gate();
            float leanX = (float) (WHIRL_LEAN * fire.params.m10()), leanZ = (float) (WHIRL_LEAN * fire.params.m11());
            List<FireStorm.Whirl> list = a.storm.whirls();
            for (int i = 0; i < list.size(); i++) {
                FireStorm.Whirl w = list.get(i);
                double strength = w.strength(seconds) * w.fire(clock) * gate * a.storm.fuelAt(w.x(), w.z());
                if (strength < 0.01) continue;
                float x = (float) (w.baseX(seconds) - eye.x), z = (float) (w.baseZ(seconds) - eye.z), y = (float) (a.storm.whirlGround(i) - eye.y);
                float h = (float) w.height(), reach = (float) (w.radius() * 3);
                LO.set(x - reach + Math.min(0, leanX * h), y - 4, z - reach + Math.min(0, leanZ * h));
                HI.set(x + reach + Math.max(0, leanX * h), y + h, z + reach + Math.max(0, leanZ * h));
                if (frustum.intersectAab(LO, HI, SIDES_AND_NEAR) >= 0) continue;
                double dist = Math.hypot(x, z);
                // insert among the nearest CANDIDATES, dropping the farthest; first WHIRLS enter the frame
                int at = Math.min(n, CANDIDATES - 1);
                if (n == CANDIDATES && dist >= DIST[at]) continue;
                while (at > 0 && DIST[at - 1] > dist) {
                    DIST[at] = DIST[at - 1];
                    SLOT[at] = SLOT[at - 1];
                    INDEX[at] = INDEX[at - 1];
                    copy(at - 1, at);
                    at--;
                }
                DIST[at] = dist;
                SLOT[at] = j;
                INDEX[at] = i;
                set(POS[at], x, z, y, (float) w.radius());
                set(SHAPE[at], h, (float) strength, (float) (seconds - w.startS()), w.spin());
                set(LEAN[at], leanX, leanZ, fire.params.m20(), (float) w.phase());
                grow(f, LO, HI);
                n = Math.min(CANDIDATES, n + 1);
            }
        }
        int shown = Math.min(n, WHIRLS);
        for (int c = 0; c < shown; c++) {
            column(f.whirlPos, c, POS[c]);
            column(f.whirlShape, c, SHAPE[c]);
            column(f.whirlLean, c, LEAN[c]);
        }
        return shown;
    }

    private static void copy(int from, int to) {
        System.arraycopy(POS[from], 0, POS[to], 0, 4);
        System.arraycopy(SHAPE[from], 0, SHAPE[to], 0, 4);
        System.arraycopy(LEAN[from], 0, LEAN[to], 0, 4);
    }

    private static void set(float[] v, float a, float b, float c, float d) {
        v[0] = a;
        v[1] = b;
        v[2] = c;
        v[3] = d;
    }

    private static void column(Matrix4f m, int c, float[] v) {
        switch (c) {
            case 0 -> m.m00(v[0]).m01(v[1]).m02(v[2]).m03(v[3]);
            case 1 -> m.m10(v[0]).m11(v[1]).m12(v[2]).m13(v[3]);
            case 2 -> m.m20(v[0]).m21(v[1]).m22(v[2]).m23(v[3]);
            default -> m.m30(v[0]).m31(v[1]).m32(v[2]).m33(v[3]);
        }
    }

    /** Expand storm and pall bounds to {@code lo..hi}. */
    private static void grow(PallPass.Frame f, Vector3f lo, Vector3f hi) {
        f.fireMin.min(lo);
        f.fireMax.max(hi);
        f.min.min(lo);
        f.max.max(hi);
    }

    /** Scenario line: storm of the first detonation that has one. */
    static String describe() {
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            FireStorm s = a.storm;
            if (s.cells() == 0) continue;
            double seconds = a.ticks(0) / 20.0;
            int live = 0;
            for (FireStorm.Whirl w : s.whirls()) if (w.strength(seconds) > 0) live++;
            return String.format(Locale.ROOT, "strike #%d at %.0f s: %d sources (%.0f-block cells, map %d²), burning %.0f of %.0f, gate %.2f, whirls %d of %d now (%d in frame)",
                    a.d.id(), seconds, s.cells(), s.cell(), s.side(), s.burning(), s.total(), s.gate(), live, s.whirls().size(), lastWhirls);
        }
        return "none";
    }
}
