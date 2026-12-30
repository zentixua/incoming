package ua.zentix.incoming.client.nuclear;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.fx.Effects;
import ua.zentix.incoming.client.fx.particle.Fx;
import ua.zentix.incoming.client.matter.MatterGame;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.grid.Districts;
import ua.zentix.incoming.grid.GridLights;
import ua.zentix.incoming.grid.Outage;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.flash.FlashChar;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.FlashPyrolysis;
import ua.zentix.incoming.nuclear.model.Fragility;
import ua.zentix.incoming.nuclear.model.PulseIgnition;
import ua.zentix.incoming.nuclear.world.Kindling;
import ua.zentix.incoming.nuclear.world.ThermalShadow;
import ua.zentix.incoming.util.Palettes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * What the flash does to its surroundings in the first seconds, before the wave (live only — never spawned from a replay seek):
 * <ul>
 *     <li>EMP — grid streetlights and lamps (those affected by blackout, {@link GridLights}) in districts blacked out by the strike (radius
 *     from the server, from grid settings) short out: blue arc, jagged discharge and sparks, staggered, mostly at once, until wave
 *     arrival at the lamp and no later than {@link #ARC_WINDOW} ticks; the arc crackles — 2–4 discharges spaced 1–3 ticks, with some lamps
 *     repeating later. The client finds them in local chunks through section palettes, up to {@link #SECTIONS_PER_TICK} sections per tick,
 *     nearest first; arcs capped at {@link #MAX_ARCS}. Substations are excluded: the strike disables them on the server
 *     ({@code Blackouts.nuke}), and each has its own failure arc ({@code GridEffects.failure}); a second would be
 *     redundant;</li>
 *     <li>smoke wisps from flash-heated surfaces: roofs, grassy ground, foliage and wooden walls facing the ball emit pyrolysis
 *     smoke until the wave reaches them ({@link Smoke}). Locations are fixed points of a world grid around the eye (out to
 *     {@link #SMOKE_RANGE} blocks, every direction); light follows char ({@link FlashChar}): pulse × angle × shadow from client
 *     heightmaps; the amount is bounded by what the surface holds ({@link FlashPyrolysis}); the smoke is the matter engine's
 *     ({@link MatterGame#smoulder}).</li>
 * </ul>
 */
public final class FlashAftermath {
    /** Maximum EMP arcs (nearest to the camera). */
    static final int MAX_ARCS = 48;
    /** Sections inspected per tick for lamps. */
    static final int SECTIONS_PER_TICK = 48;
    /** Lamps no longer short out after this many ticks from the flash. */
    static final int ARC_WINDOW = 50;
    /** Bluish-white arc light and blue edge — as for the substation ({@code GridEffects}). */
    private static final int ARC = 0xDCE8FF, ARC_EDGE = 0x5A7CFF;
    /** Jagged discharge segments and points per segment. */
    private static final int BOLT_SEGMENTS = 5, BOLT_DOTS = 3;
    /** Range of smoke-wisp probes around the eye, blocks. */
    static final double SMOKE_RANGE = 128;
    /** Median and spread of light exposure that makes a surface smoke, cal/cm². */
    static final double SMOKE_Q = 5, SMOKE_BETA = 0.6;

    /** Arcs in the latest detonation and pyrolysis smoke emissions (client scenario line). */
    private static volatile int lastArcs = -1;
    private static volatile int puffs;

    private FlashAftermath() {}

    /** {@code SCENARIO} line: EMP arcs found for the latest detonation and smoke-wisp locations. */
    public static String describe() {
        return "emp arcs " + lastArcs + ", scorch smoke " + puffs + " puffs";
    }

    /**
     * Live detonation: EMP and smoke wisps. {@code blackout} is the radius in which the server blacks out the grid ({@code Blackouts.nukeRadius}); 0 —
     * no blackout (disabled in settings), so lamps do not short out: otherwise they would "burn out" yet stay lit.
     */
    static void detonation(Detonation d, DoubleUnaryOperator clock, double blackout) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        lastArcs = 0;
        puffs = 0;
        if (blackout > 0) Effects.add(new Emp(d, blackout, level));
        Effects.add(new Smoke(d, clock));
    }

    // ---------------------------------------------------------------- EMP

    private static boolean mayHave(LevelChunkSection s) {
        return s.getStates().maybeHas(FlashAftermath::lit);
    }

    /**
     * Which sections of a chunk may have a lit lamp, as they were looked at. Block by block a section's list of kinds only grows, or is another one: while it is the same and as long, no
     * kind has come to it, and the answer stands. A chunk sent whole again may write into the same list: it is forgotten ({@link #arrived}).
     */
    static final class Lamps {
        private final Object[] kinds;
        private final int[] many;
        private final boolean[] may;

        Lamps(LevelChunkSection[] secs) {
            kinds = new Object[secs.length];
            many = new int[secs.length];
            may = new boolean[secs.length];
            for (int i = 0; i < secs.length; i++) {
                kinds[i] = secs[i].getStates().data.palette();
                many[i] = secs[i].getStates().data.palette().getSize();
                may[i] = mayHave(secs[i]);
            }
        }

        /** The answer for section {@code i} now, asked anew where it is another. */
        boolean may(LevelChunkSection[] secs, int i) {
            var now = i < kinds.length ? secs[i].getStates().data.palette() : null;
            return now != null && now == kinds[i] && now.getSize() == many[i] ? may[i] : mayHave(secs[i]);
        }
    }

    /** Chunks looked through while the missile flies. */
    private static final Long2ObjectOpenHashMap<Lamps> LOOKED = new Long2ObjectOpenHashMap<>();
    /** Chunks looked through a tick: the default view in four seconds, the farthest in the half minute of a fall. */
    private static final int LOOKS = 8;
    private static int looked;

    /** A burst is on its way: the next chunks of the view. */
    static void foretell(ClientLevel level, Vec3 cam) {
        int view = Minecraft.getInstance().options.getEffectiveRenderDistance(), wide = 2 * view + 1;
        for (int n = 0; n < LOOKS && looked < wide * wide; n++, looked++) {
            int cx = (Mth.floor(cam.x) >> 4) - view + looked % wide, cz = (Mth.floor(cam.z) >> 4) - view + looked / wide;
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk != null) LOOKED.put(ChunkPos.asLong(cx, cz), new Lamps(chunk.getSections()));
        }
    }

    /** A chunk came, new or once more: what was seen of it is of no use. */
    public static void arrived(net.neoforged.neoforge.event.level.ChunkEvent.Load e) {
        if (e.getLevel().isClientSide()) LOOKED.remove(e.getChunk().getPos().toLong());
    }

    /** No burst is on its way. */
    static void forget() {
        looked = 0;
        LOOKED.clear();
    }

    /**
     * Search sections near the camera for lamps, nearest first, and arcs: each found lamp gets its discharges immediately. Searching the
     * entire render distance takes longer than the wave (a global section palette always answers "maybe" to "is there a lamp"), so
     * a lamp found after its wave has passed or {@link #ARC_WINDOW} has elapsed does not short out.
     */
    private static final class Emp implements Effects.Effect {
        private final Detonation d;
        private final RandomSource rnd;
        private final List<long[]> sections = new ArrayList<>();
        private final List<Arc> arcs = new ArrayList<>();
        private int next;

        Emp(Detonation d, double radius, ClientLevel level) {
            this.d = d;
            this.rnd = RandomSource.create(d.seed() ^ 0x5EED);
            // sections near the camera in districts blacked out by the server (one district per chunk, as for blackout): nearest first
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            int view = Minecraft.getInstance().options.getEffectiveRenderDistance();
            int ccx = Mth.floor(cam.x) >> 4, ccz = Mth.floor(cam.z) >> 4;
            for (int cz = ccz - view; cz <= ccz + view; cz++) {
                for (int cx = ccx - view; cx <= ccx + view; cx++) {
                    if (!Outage.covers(d.burst().x, d.burst().z, radius, Districts.of(cx, cz))) continue;
                    LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk == null) continue;
                    LevelChunkSection[] secs = chunk.getSections();
                    Lamps known = LOOKED.get(ChunkPos.asLong(cx, cz));
                    for (int i = 0; i < secs.length; i++)
                        if (!secs[i].hasOnlyAir() && (known != null ? known.may(secs, i) : mayHave(secs[i]))) sections.add(new long[]{cx, i, cz});
                }
            }
            sections.sort(Comparator.comparingDouble(s -> Math.hypot((s[0] << 4) + 8 - cam.x, (s[2] << 4) + 8 - cam.z)));
        }

        @Override
        public boolean tick(ClientLevel level, int t) {
            boolean searching = next < sections.size() && arcs.size() < MAX_ARCS && t < ARC_WINDOW;
            if (searching) scan(level, t);
            boolean left = searching;
            for (Arc a : arcs) {
                for (int i = 0; i < a.strikes.length; i++) {
                    // lamp still present (lit or already blacked out — that is what disabled it), not demolished
                    if (a.strikes[i] == t && lamp(level.getBlockState(a.pos))) arc(level, a, a.strength[i]);
                    if (a.strikes[i] > t) left = true;
                }
            }
            return left;
        }

        /** Sections per tick: arcs at their lit lamps, nearest to the camera first, up to {@link #MAX_ARCS} total. */
        private void scan(ClientLevel level, int t) {
            List<BlockPos> found = new ArrayList<>();
            for (int n = 0; n < SECTIONS_PER_TICK && next < sections.size(); n++) {
                long[] s = sections.get(next++);
                LevelChunk chunk = level.getChunkSource().getChunkNow((int) s[0], (int) s[2]);
                if (chunk == null) continue;
                LevelChunkSection sec = chunk.getSections()[(int) s[1]];
                // exact palette count is cheaper than scanning positions: a lampless section is skipped
                if (!Palettes.contains(sec.getStates(), FlashAftermath::lit)) continue;
                int y0 = chunk.getMinBuildHeight() + ((int) s[1] << 4);
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            if (lit(sec.getBlockState(x, y, z))) found.add(new BlockPos(((int) s[0] << 4) + x, y0 + y, ((int) s[2] << 4) + z));
                        }
                    }
                }
            }
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            found.sort(Comparator.comparingDouble(p -> p.distToCenterSqr(cam)));
            for (BlockPos pos : found) {
                if (arcs.size() >= MAX_ARCS) break;
                Arc a = schedule(pos, t);
                if (a != null) arcs.add(a);
            }
            lastArcs = arcs.size();
        }

        /**
         * Discharges of a lamp found at tick {@code t}. Shorts are staggered, mostly at once, until wave arrival at the lamp
         * (afterward it is in dust and debris) and no later than {@link #ARC_WINDOW}; at small strike scale the wave arrives in ticks, so
         * the lamp gets fewer discharges or none. The arc does not stop immediately: discharge repeats until the circuit
         * opens (2–4 times spaced 1–3 ticks); some lamps short again later, more weakly. Null — already too late.
         */
        @Nullable
        private Arc schedule(BlockPos pos, int t) {
            int wave = (int) d.arrivalTicks(Math.hypot(pos.getX() + 0.5 - d.burst().x, pos.getZ() + 0.5 - d.burst().z));
            int last = Math.min(wave, ARC_WINDOW);
            if (t >= last) return null;
            float r = rnd.nextFloat();
            int at = t + (int) (r * r * (last - t));
            int again = rnd.nextFloat() < 0.4f ? at + 8 + rnd.nextInt(16) : -1;
            int first = 2 + rnd.nextInt(3), second = again < 0 ? 0 : 1 + rnd.nextInt(2);
            IntArrayList strikes = new IntArrayList(first + second);
            FloatArrayList strength = new FloatArrayList(first + second);
            for (int i = 0, when = at; i < first + second; i++) {
                boolean late = i >= first;
                when = i == 0 ? at : i == first ? again : when + 1 + rnd.nextInt(3);
                float s = (late ? 0.6f : 1) * (i == 0 || i == first ? 1 : 0.55f + 0.35f * rnd.nextFloat());
                if (when >= wave) continue;
                strikes.add(when);
                strength.add(s);
            }
            return new Arc(pos, strikes.toIntArray(), strength.toFloatArray());
        }

        private void arc(ClientLevel level, Arc a, float strength) {
            Vec3 at = Vec3.atCenterOf(a.pos).add(rnd.nextGaussian() * 0.15, 0.2 + rnd.nextGaussian() * 0.1, rnd.nextGaussian() * 0.15);
            // smooth glow: nearest-pixel sampling breaks a large flash into texture-pixel squares
            Fx.flash().smooth().color(ARC, ARC_EDGE).size(1.4f * strength, 2.6f * strength).life(2 + rnd.nextInt(2)).spawn(level, at);
            Fx.flash().smooth().color(0xFFFFFF, ARC).size(0.5f, 0.9f).life(2).spawn(level, at);
            // the discharge itself is a jagged line of star-shaped sparks out and down from the lamp: a light patch on ground already lit by the flash
            // is barely visible by day, as are soft dots; star-shaped sparks remain visible. Directly down the
            // pole, the lamp and pole would hide the jagged line
            double dir = rnd.nextDouble() * Math.PI * 2, ox = Math.cos(dir) * 0.24, oz = Math.sin(dir) * 0.24;
            Vec3 p = at;
            for (int seg = 0; seg < BOLT_SEGMENTS; seg++) {
                Vec3 q = p.add(ox + rnd.nextGaussian() * 0.09, -0.14 + rnd.nextGaussian() * 0.09, oz + rnd.nextGaussian() * 0.09);
                for (int k = 0; k < BOLT_DOTS; k++) {
                    Fx.spark().color(0xFFFFFF, 0x9FB4FF).size(0.11f * strength, 0.07f).life(2).spawn(level, p.lerp(q, (double) k / BOLT_DOTS));
                }
                p = q;
            }
            int n = (int) (6 * strength);
            for (int i = 0; i < n; i++) {
                Fx.spark().color(0xFFFFFF, 0x80A0FF).vel(rnd.nextGaussian() * 0.18, 0.05 + rnd.nextDouble() * 0.25, rnd.nextGaussian() * 0.18)
                        .life(8 + rnd.nextInt(14)).gravity(0.05f).spawn(level, at);
            }
        }
    }

    /** Grid lamp: arc discharge ticks and strengths. */
    private static final class Arc {
        final BlockPos pos;
        final int[] strikes;
        final float[] strength;

        Arc(BlockPos pos, int[] strikes, float[] strength) {
            this.pos = pos;
            this.strikes = strikes;
            this.strength = strength;
        }
    }

    /** Lit visible grid lamp: EMP shorts it out. */
    private static boolean lit(BlockState st) {
        return GridLights.isLit(st) && st.getRenderShape() == RenderShape.MODEL;
    }

    /** Visible grid lamp, lit or blacked out (its twin): still present, not demolished. */
    private static boolean lamp(BlockState st) {
        return (GridLights.isLit(st) || GridLights.isUnlit(st)) && st.getRenderShape() == RenderShape.MODEL;
    }

    // ---------------------------------------------------------------- smoke wisps

    /**
     * Flash smoke wisps come from pyrolysis, not combustion: light above the charring threshold ({@link #SMOKE_Q}, spread {@link #SMOKE_BETA}
     * per {@link Fragility}) heats wood, foliage and grass surfaces, releasing volatiles — whitish tar smoke
     * seen rising from houses in Nevada tests before wave arrival (Glasstone and Dolan 1977, §7.27, §7.40–7.45). No flame: the server
     * places fire (flash layer). Probes — one per {@link #SMOKE_CELL}-block cell of a world-anchored grid around the eye, in every
     * direction out to {@link #SMOKE_RANGE} blocks, at a point fixed in the cell by the detonation seed (the same ground smokes
     * wherever the camera looks); each smoking location gives its smoke to the matter engine at once ({@link MatterGame#smoulder}):
     * <ul>
     * <li>volatiles — what the bed under the probe holds and the light can dry and gasify ({@link FlashPyrolysis}: green turf 0.166 kg/m²
     * at 120 % moisture, cured grass at 6 %, outer canopy, the heated layer of wood), less what
     * its own smoke shades ({@link FlashPyrolysis#veiled}), over the cell's area;</li>
     * <li>smoke from them — {@value #SMOKE_YIELD} kg per kg (est.) (smoldering wood aerosol yield 0.01–0.1), extinction
     * {@value #SMOKE_K} m²/kg (~4.4 m²/g for smoldering smoke, Mulholland, SFPE Handbook; (est.) from memory), whitish;</li>
     * <li>heat into air — {@value #TO_AIR} of absorbed heat (est.).</li>
     * </ul>
     * The wisps go with the world's wind; the wave's dust covers them.
     */
    static final double SMOKE_CELL = 6;
    /** Probes per tick, nearest first: the ~1430 cells within range take the first 15 flash ticks. */
    static final int SMOKE_PER_TICK = 96;
    static final double SMOKE_YIELD = 0.05, SMOKE_K = 4.4e3, TO_AIR = 0.1;

    /** Grid probes: emit pyrolysis smoke where light heated a surface above threshold and the wave has not arrived. */
    private static final class Smoke implements Effects.Effect {
        private final Detonation d;
        private final DoubleUnaryOperator clock;
        private final double reach;
        /** Probe cells (x, z cell indices packed), nearest to the eye first; null until the first tick. */
        private long[] cells;
        private int probed;

        Smoke(Detonation d, DoubleUnaryOperator clock) {
            this.d = d;
            this.clock = clock;
            double lo = 0, hi = Math.max(1, d.ruinRadius());
            for (int i = 0; i < 30; i++) {
                double r = (lo + hi) / 2;
                if (Fragility.possible(d.fluence(d.burst().add(r, 0, 0)), SMOKE_Q, SMOKE_BETA)) lo = r;
                else hi = r;
            }
            this.reach = lo;
        }

        @Override
        public boolean tick(ClientLevel level, int effectTick) {
            double age = clock.applyAsDouble(0);
            if (!Double.isFinite(age) || reach <= 0 || cells != null && probed >= cells.length) return false;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (cells == null) cells = cells(cam);
            double area = SMOKE_CELL * SMOKE_CELL, pulse = FireballModel.pulseSeconds(d.yieldKt());
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            // light comes from the fireball, not the burst point (a surface burst's point lies on the ground)
            Vec3 ball = ThermalShadow.aim(d);
            for (int k = 0; k < SMOKE_PER_TICK && probed < cells.length; k++, probed++) {
                long cell = cells[probed];
                int cx = (int) (cell >> 32), cz = (int) cell;
                RandomSource rnd = RandomSource.create(d.seed() ^ 0x5307E ^ cell * 0x9E3779B97F4A7C15L);
                int x = Mth.floor((cx + rnd.nextDouble()) * SMOKE_CELL), z = Mth.floor((cz + rnd.nextDouble()) * SMOKE_CELL);
                double dist = Math.hypot(x + 0.5 - d.burst().x, z + 0.5 - d.burst().z);
                if (dist > reach) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                if (top <= level.getMinBuildHeight()) continue;
                Direction face = Direction.UP;
                int y = top;
                // half the probes: wall facing the ball under a roof
                if (rnd.nextBoolean()) {
                    face = Direction.getNearest(d.burst().x - x - 0.5, 0, d.burst().z - z - 0.5);
                    y = top - rnd.nextInt(8);
                }
                Vec3 at = FlashChar.front(x, y, z, face);
                double wave = d.arrivalTicks(d.burst().distanceTo(at));
                if (age >= wave) continue;
                BlockState st = level.getBlockState(m.set(x, y, z));
                FlashPyrolysis.Bed bed = bed(level, st, m, face);
                if (bed == null) continue;
                BlockState ahead = level.getBlockState(m.move(face));
                if (!ahead.isAir() && !ahead.canBeReplaced()) continue;
                double cos = FlashChar.incidence(ball, x, y, z, face);
                if (cos <= 0) continue;
                double q = d.fluence(at) * cos;
                if (!Fragility.possible(q, SMOKE_Q, SMOKE_BETA)) continue;
                q *= ThermalShadow.share(level, d, at);
                if (!Fragility.possible(q, SMOKE_Q, SMOKE_BETA)) continue;
                if (!Fragility.hit(q, SMOKE_Q, SMOKE_BETA, rnd.nextGaussian())) continue;
                double volatiles = FlashPyrolysis.veiled(FlashPyrolysis.volatiles(bed, q, pulse), SMOKE_YIELD * SMOKE_K, cos) * area;
                if (volatiles <= 0) continue;
                double absorbed = FlashPyrolysis.ABSORB * q * FlashPyrolysis.CAL_CM2 * area;
                MatterGame.smoulder(at, SMOKE_YIELD * volatiles * SMOKE_K, TO_AIR * absorbed, 0.5 * SMOKE_CELL, d.seed() ^ cell);
                puffs++;
            }
            return true;
        }

        /** Grid cells whose square lies within {@link #SMOKE_RANGE} of {@code eye}, nearest first. */
        private static long[] cells(Vec3 eye) {
            int r = (int) Math.ceil(SMOKE_RANGE / SMOKE_CELL), ex = Mth.floor(eye.x / SMOKE_CELL), ez = Mth.floor(eye.z / SMOKE_CELL);
            List<long[]> in = new ArrayList<>();
            for (int cz = ez - r; cz <= ez + r; cz++) {
                for (int cx = ex - r; cx <= ex + r; cx++) {
                    double d = Math.hypot((cx + 0.5) * SMOKE_CELL - eye.x, (cz + 0.5) * SMOKE_CELL - eye.z);
                    if (d <= SMOKE_RANGE) in.add(new long[]{(long) cx << 32 | (cz & 0xFFFFFFFFL), Double.doubleToLongBits(d)});
                }
            }
            in.sort(Comparator.comparingDouble(c -> Double.longBitsToDouble(c[1])));
            long[] out = new long[in.size()];
            for (int i = 0; i < out.length; i++) out[i] = in.get(i)[0];
            return out;
        }

        /** Fuel bed a surface face presents to the pulse; null — none (stone, soil, glass). */
        @Nullable
        private static FlashPyrolysis.Bed bed(ClientLevel level, BlockState st, BlockPos at, Direction face) {
            if (st.isAir()) return null;
            if (st.is(BlockTags.LEAVES)) return FlashPyrolysis.Bed.FOLIAGE;
            if (face == Direction.UP && (st.is(Blocks.HAY_BLOCK) || Kindling.of(st) == PulseIgnition.Fuel.GRASS)) return FlashPyrolysis.Bed.CURED_GRASS;
            if (FlashChar.material(st) == FlashChar.CHARS) return FlashPyrolysis.Bed.WOOD;
            if (face == Direction.UP && (st.is(Blocks.GRASS_BLOCK) || st.is(BlockTags.REPLACEABLE_BY_TREES))) {
                return Kindling.cured(level.getBiome(at)) ? FlashPyrolysis.Bed.CURED_GRASS : FlashPyrolysis.Bed.GREEN_GRASS;
            }
            return null;
        }
    }
}
