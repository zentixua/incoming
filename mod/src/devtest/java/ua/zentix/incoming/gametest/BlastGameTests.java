package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.blast.law.Blast;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.nuclear.model.BlastDamage;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.blast.law.FuelBall;
import ua.zentix.incoming.nuclear.model.PulseIgnition;
import ua.zentix.incoming.nuclear.world.BlockResponse;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.Warheads;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;

/**
 * Explosion of a warhead according to charge (S3): blocks break down to the Jarrett radii of their threshold, gases knock out the room,
 *  crater - according to the law of charge, fire - only in a ball of fuel, bodies - according to pressure. Radii - from the spec
 *  ({@code WeaponSpec.charge}) and the law ({@link BlastDamage}), tolerance ±20% (dispersion of block thresholds - ±15%).
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlastGameTests {
    /**
     * Middle of the site “range”: grass block (floor – 11 layers: stone, earth, grass; GameTest places the template on the block above)
     *  and the first air above it.
     */
    private static final BlockPos GRASS = new BlockPos(32, 11, 32), CENTER = GRASS.above();

    private BlastGameTests() {}


    /** {@link #sampledPosts} with the nearest ray sample distance in each block: where the wave reads its pressure there. */
    static java.util.Map<BlockPos, Double> sampledDistances(BlockPos c, Vec3 at, int n) {
        java.util.Map<BlockPos, Double> sampled = new java.util.HashMap<>();
        for (int j = 0; j < 16; j++) for (int k = 0; k < 16; k++) for (int l = 0; l < 16; l++) {
            if (j != 0 && j != 15 && k != 0 && k != 15 && l != 0 && l != 15) continue;
            double x = (float) j / 15.0F * 2.0F - 1.0F;
            double y = (float) k / 15.0F * 2.0F - 1.0F;
            double z = (float) l / 15.0F * 2.0F - 1.0F;
            double len = Math.sqrt(x * x + y * y + z * z);
            x /= len; y /= len; z /= len;
            for (double d = 0; d <= 2 * n + 2; d += 0.3) {
                BlockPos p = BlockPos.containing(at.x + x * d, at.y + y * d, at.z + z * d);
                if (p.getY() < c.getY() || p.getY() > c.getY() + 1) break;
                sampled.merge(p, d, Math::min);
            }
        }
        return sampled;
    }

    /**
     * The missile crater follows the charge law (D = 0,65·∛W, depth is a quarter) in its own soil: dry soil
     * (earth, sand, gravel embankments) has multiplier 1 (complaint 23.10: gravel under tracks was treated as rock,
     * ×0,7, and sand as water-saturated, ×1,3). How many whole blocks one missile crater
     * takes hangs on where it stands, so use nine craters on a grid 12 m apart and their sum: by the law 9 × 4,0 = 36 m³, eight
     * times that as all craters are dug twice as large ({@link Blast#CRATER}); rock would give a third, saturated soil twice as much. Debris does not settle as blocks during the check:
     * only removed soil is counted; each hole stays within the rim (2 r + 1).
     */
    private static void craterTest(GameTestHelper h, Block ground, CraterModel.Soil soil) {
        ServerLevel level = h.getLevel();
        boolean debris = IncomingConfig.SERVER.debrisStay.get();
        IncomingConfig.SERVER.debrisStay.set(false);
        StrikeGameTests.afterTest(h, () -> IncomingConfig.SERVER.debrisStay.set(debris));
        BlockPos grass = h.absolutePos(GRASS);
        h.assertTrue(ua.zentix.incoming.warhead.GroundMaterial.of(ground.defaultBlockState()).soil() == soil, ground + " - not " + soil);
        // the top three layers are the soil being tested: a rocket crater less than a meter deep is entirely in it
        for (BlockPos p : BlockPos.betweenClosed(grass.offset(-18, -2, -18), grass.offset(18, 0, 18))) level.setBlock(p, ground.defaultBlockState(), 2);
        List<BlockPos> soilBlocks = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(grass.offset(-18, -4, -18), grass.offset(18, 0, 18))) soilBlocks.add(p.immutable());
        double tnt = WeaponType.MISSILE.spec().charge(), rc = Blast.CRATER * CraterModel.chargeRadius(tnt, soil);
        List<Vec3> hits = new ArrayList<>();
        for (int i = -1; i <= 1; i++) {
            for (int k = -1; k <= 1; k++) hits.add(Vec3.atBottomCenterOf(grass.offset(12 * i, 1, 12 * k)));
        }
        for (Vec3 at : hits) Warheads.detonate(level, WeaponType.MISSILE, at, null, null);
        double law = hits.size() * Math.pow(Blast.CRATER, 3) * CraterModel.chargeVolume(tnt, soil);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "hit queue is not empty");
            int dug = 0;
            double far = 0;
            for (BlockPos p : soilBlocks) {
                // removed - empty space; fire is also emptiness
                BlockState now = level.getBlockState(p);
                if (!now.isAir() && !(now.getBlock() instanceof BaseFireBlock)) continue;
                dug++;
                double near = Double.MAX_VALUE;
                for (Vec3 at : hits) near = Math.min(near, Math.hypot(p.getX() + 0.5 - at.x, p.getZ() + 0.5 - at.z));
                far = Math.max(far, near);
            }
            String got = String.format(Locale.ROOT, "%s: removed %d blocks in %d crater up to %.1f m (law: %.1f m³, r %.1f)",
                    ground, dug, hits.size(), far, law, rc);
            Incoming.LOG.info("BLASTBENCH crater {}", got);
            // which edge blocks go hangs on the place, and the tests stand elsewhere each run: 279-317 in 150 runs by a law of 291, with what the wave breaks beside the bowl
            h.assertTrue(dug >= 0.6 * law && dug <= 1.7 * law, got);
            h.assertTrue(far <= 2 * rc + 1, got);
        });
    }

    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_crater", skyAccess = true)
    public static void craterMatchesChargeLaw(GameTestHelper h) {
        craterTest(h, Blocks.DIRT, CraterModel.Soil.DRY);
    }

    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_crater_gravel", skyAccess = true, manualOnly = true)
    public static void craterInRailBallastIsLooseGround(GameTestHelper h) {
        craterTest(h, Blocks.GRAVEL, CraterModel.Soil.DRY);
    }

    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_crater_sand", skyAccess = true, manualOnly = true)
    public static void craterInDrySandIsDryGround(GameTestHelper h) {
        craterTest(h, Blocks.SAND, CraterModel.Soil.DRY);
    }

    /**
     * Fire after the ball of fuel (complaint 23.10: after the rocket, almost every block in the circle burned - roofs, sand, rails).
     * Around the impact on the grass: pillars of logs (thick wood) on the beams 3–20 m, pillars of foliage and hay (thin) on their rays
     *  inside the ball, a log near the crater, grass and poppies on the grass (burning in their place). The fire of the ball is set only for
     * fuel: for leaves and hay - with a share of their threshold ({@link PulseIgnition}), for logs - not; not a single fire of the ball stands on a
     *  floor that itself does not burn (the floor is grass and turf; this is how sand and rails “burned”), and everything is in the ball. The fuel that remains in the
     *  crater burns on the floor at the impact with its cells (as much as the area of ​​the law) - this is the fire of the
     *  fuel, not the fire of the ball; the log has only this kind of fire. The ball floats to 0,75·D: a crown of foliage above the impact at a height of D
     *  (outside the previous hemisphere D/2) lights up (BLASTSEQ D18). “Grad” has no fuel - no fire. Fire vanilla does not grow during the
     *  check ({@code doFireTick}), the wave of blocks does not break: only ignition is considered.
     */
    private static void fireTest(GameTestHelper h, WeaponType weapon) {
        ServerLevel level = h.getLevel();
        onlyIgnition(h);
        Burning.onlyWhatWasLit(h);
        Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(CENTER));
        WeaponSpec spec = weapon.spec();
        double ballKg = FuelBall.ballKg(spec.fuelAtImpact());
        double r = FuelBall.diameter(ballKg) / 2, wet = Math.sqrt(spec.pool().cells() / Math.PI);
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        // logs: 16 rays, 3–20 m; thin - between them, 2,5 m to the edge of the ball
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8, d = 3 + i * 17 / 15.0;
            column(level, at, a, d, Blocks.OAK_LOG.defaultBlockState());
            double thin = 2.5 + (Math.max(r, 3) - 3) * i / 15.0;
            column(level, at, a + Math.PI / 16, thin, i % 2 == 0 ? leaves : Blocks.HAY_BLOCK.defaultBlockState());
        }
        // log near the crater - in a circle of burning fuel
        level.setBlock(BlockPos.containing(at.x + 1, at.y, at.z), Blocks.OAK_LOG.defaultBlockState(), 2);
        // plants on the grass (grass, flowers) in a circle 2,5 m to the edge of the ball: they burn in their place
        java.util.Set<BlockPos> plants = new java.util.HashSet<>();
        for (int i = 0; i < 24; i++) {
            double a = (i + 0.25) * Math.PI / 12, d = 2.5 + (Math.max(r, 3) - 3) * (i % 6) / 5.0;
            BlockPos p = BlockPos.containing(at.x + Math.cos(a) * d, at.y, at.z + Math.sin(a) * d);
            if (!level.getBlockState(p).isAir()) continue;
            level.setBlock(p, (i % 2 == 0 ? Blocks.SHORT_GRASS : Blocks.POPPY).defaultBlockState(), 2);
            plants.add(p.immutable());
        }
        // crown above the ball: at a height of D (not higher than the platform), outside the previous hemisphere D/2 at the point of impact - the ball floats up to it
        int crownY = (int) Math.min(Math.round(2 * r), 26), crownR = 6;
        java.util.List<BlockPos> crown = new java.util.ArrayList<>();
        if (r > 0) {
            for (int dx = -crownR; dx <= crownR; dx++) {
                for (int dz = -crownR; dz <= crownR; dz++) {
                    BlockPos p = BlockPos.containing(at.x + dx, at.y + crownY, at.z + dz);
                    level.setBlock(p, leaves, 2);
                    crown.add(p);
                }
            }
        }
        StrikeGameTests.afterTest(h, () -> {
            for (BlockPos p : crown) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(p.above(), Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(p.below(), Blocks.AIR.defaultBlockState(), 2);
            }
        });
        Warheads.detonate(level, weapon, at, null, null);
        // all that has burnt since the blast, each as it stood when it caught: grass is burnt out before a long strike is over
        java.util.Map<BlockPos, BlockState> lit = new java.util.HashMap<>();
        Set<BlockPos> crownLit = new HashSet<>();
        int[] most = {0};
        h.onEachTick(() -> {
            for (BlockPos p : crown) if (Fires.burns(level, p)) crownLit.add(p);
            Set<BlockPos> fuelCells = new HashSet<>(FuelFireGameTests.pool(level, at));
            most[0] = Math.max(most[0], fuelCells.size());
            // fire fuel crater - on the floor at the impact, on its cells: it should stand on the ground
            for (BlockPos p : fuelCells) h.assertTrue(Vec3.atCenterOf(p).distanceTo(at) <= wet + 1.5,
                    String.format(Locale.ROOT, "%s: fuel cell at %.1f m - further than its circle %.1f m", weapon, Vec3.atCenterOf(p).distanceTo(at), wet));
            for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(CENTER.offset(-24, -1, -24)), h.absolutePos(CENTER.offset(24, 6, 24)))) {
                BlockState now = level.getBlockState(p);
                if ((now.getBlock() instanceof BaseFireBlock || Fires.burns(level, p)) && !fuelCells.contains(p)) lit.putIfAbsent(p.immutable(), now);
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "hit queue is not empty");
            int canopy = crownLit.size(), fuel = most[0];
            int fires = lit.size(), thin = 0, solid = 0, floor = 0, plant = 0;
            double far = 0;
            for (var e : lit.entrySet()) {
                BlockPos p = e.getKey();
                BlockState burning = e.getValue();
                far = Math.max(far, Vec3.atCenterOf(p).distanceTo(at));
                // the fuel itself burns; a flame of its own beside it stands on ground that does not burn
                if (plants.contains(p)) plant++;
                else if (burning.getBlock() instanceof BaseFireBlock) floor++;
                else if (burning.is(Blocks.OAK_LEAVES) || burning.is(Blocks.HAY_BLOCK)) thin++;
                // the log at the crater stands in burning fuel
                else if (burning.is(Blocks.OAK_LOG)) solid += Vec3.atCenterOf(p).distanceTo(at) > 2 ? 1 : 0;
                else floor++;
            }
            String got = String.format(Locale.ROOT, "%s: fire ball %d (for a thin %d, plants %d, for logs %d, on an empty floor %d) up to %.1f m (ball %.1f m), in the crown on %d m - %d, fuel cells %d (law %d)",
                    weapon, fires, thin, plant, solid, floor, far, r, crownY, canopy, fuel, spec.pool().cells());
            Incoming.LOG.info("BLASTBENCH {}", got);
            h.assertTrue(floor == 0, got);
            // a thick tree does not ignite the ball's impulse; a log has only fuel fire
            h.assertTrue(solid == 0, got);
            h.assertTrue(fuel == spec.pool().cells(), got);
            if (r > 0) {
                h.assertTrue(thin >= 4, got);
                // plants in the ball - 24: more than half of the rocket lights up (14–15); for Shahed near the ground - a fifth of grass and less towards the edge of the ball
                //  (the ball floats up), on average 2–3 - not enough to check
                if (weapon == WeaponType.MISSILE) h.assertTrue(plant >= 6, got);
                h.assertTrue(far <= r + 1.5, got);
                // the bypass reaches the edge of the ball near the ground: before, the limit of cells ended it in the sky above the surfaced ball of the rocket
                //  (on the pulse 10 cal/cm², review #467), and the foliage at the edge did not light up
                h.assertTrue(far >= r - 2.5, got);
                // it burns the crown above the rising ball (BLASTSEQ D18: before the server’s ball stood as a hemisphere D/2 at the impact)
                h.assertTrue(canopy >= 5, got);
            } else {
                // no ball of fuel: the charge's own heat lights what is thin beside it (Blasts.HEAT), and that burns for longer than a test
                h.assertTrue(far <= 4, got);
            }
        });
    }

    /** {@code doFireTick}, off on a GameTest server, is on until the end of the test: without it strikes light nothing. */
    static void fireTicks(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var rule = h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOFIRETICK);
        boolean was = rule.get();
        rule.set(true, server);
        StrikeGameTests.afterTest(h, () -> rule.set(was, server));
    }

    /** Nothing thrown stays in the world until the end of the test. */
    static void withoutRubble(GameTestHelper h) {
        boolean debris = IncomingConfig.SERVER.debrisStay.get();
        IncomingConfig.SERVER.debrisStay.set(false);
        StrikeGameTests.afterTest(h, () -> IncomingConfig.SERVER.debrisStay.set(debris));
    }

    /**
     * For the duration of the check, only ignition is considered: the wave of blocks does not break (the explosion would have blown away foliage and hay before the ball), debris
     *  does not remain, the vanilla fire does not grow ({@code doFireTick}).
     */
    private static void onlyIgnition(GameTestHelper h) {
        fireTicks(h);
        ServerLevel level = h.getLevel();
        boolean debris = IncomingConfig.SERVER.debrisStay.get(), damage = IncomingConfig.SERVER.blockDamage.get();
        IncomingConfig.SERVER.debrisStay.set(false);
        IncomingConfig.SERVER.blockDamage.set(false);
        StrikeGameTests.afterTest(h, () -> {
            IncomingConfig.SERVER.debrisStay.set(debris);
            IncomingConfig.SERVER.blockDamage.set(damage);
        });
    }

    /**
     * Columns of foliage in three blocks in a circle in {@code d} m from {@code at} ({@code n} pieces); returns their blocks. Their fire is
     * {@link #firesAt}.
     */
    private static List<BlockPos> leafRing(ServerLevel level, Vec3 at, double d, int n) {
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        List<BlockPos> placed = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n;
            BlockPos p = BlockPos.containing(at.x + Math.cos(a) * d, at.y, at.z + Math.sin(a) * d);
            for (int y = 0; y < 3; y++) {
                level.setBlock(p.above(y), leaves, 2);
                placed.add(p.above(y).immutable());
            }
        }
        return placed;
    }

    /** How many of the {@code fuel} blocks burn. */
    private static int firesAt(ServerLevel level, List<BlockPos> fuel) {
        return (int) fuel.stream().filter(p -> Fires.burns(level, p)).count();
    }

    /**
     * A rocket under a wide canopy (stone 63×63 at a height of 30 m - above the floating ball): under it - 120 thousand air cells with
     *  an impulse higher than {@code PulseIgnition.FLOOR}, three times the bypass limit. The bypass goes from near cells to far ones and
     *  reaches the foliage near the ground in 23 m, where the impulse is 6 cal/cm² (half of the foliage). Previously, it came from a larger impulse and
     *  ended in the air under a canopy at 9 cal/cm², not reaching the ground beyond the edge of the ball (review #467).
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_fire_roof", skyAccess = true, manualOnly = true)
    public static void missileFireReachesTheGroundUnderAWideRoof(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        onlyIgnition(h);
        Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(CENTER));
        List<BlockPos> roof = new ArrayList<>();
        for (int dx = -31; dx <= 31; dx++) {
            for (int dz = -31; dz <= 31; dz++) {
                BlockPos p = h.absolutePos(CENTER.offset(dx, 30, dz));
                level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
                roof.add(p);
            }
        }
        List<BlockPos> leaves = leafRing(level, at, 23, 12);
        StrikeGameTests.afterTest(h, () -> {
            for (BlockPos p : roof) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        });
        Warheads.detonate(level, WeaponType.MISSILE, at, null, null);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "hit queue is not empty");
            int fires = firesAt(level, leaves);
            Incoming.LOG.info("BLASTBENCH MISSILE under a canopy: fire near the foliage in 23 m - {}", fires);
            h.assertTrue(fires >= 6, "under a canopy near the foliage in 23 m fire " + fires);
        });
    }

    /**
     * A rocket explodes in the air, 6 m above the ground (non-contact detonation, roof breach): the detonation point is highest in the columns
     *  nearby, and the bypass does not go above it and above the ceiling of the columns - to the foliage near the ground in 6 m. Previously, the ceiling cut off the detonation point
     *  from the ground: bypass ended on one cell (review #467).
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_fire_air", skyAccess = true, manualOnly = true)
    public static void missileAirburstLightsTheGroundBelow(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        onlyIgnition(h);
        Vec3 ground = Vec3.atBottomCenterOf(h.absolutePos(CENTER));
        List<BlockPos> leaves = leafRing(level, ground, 6, 8);
        Warheads.detonate(level, WeaponType.MISSILE, ground.add(0, 6, 0), null, null);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "hit queue is not empty");
            int fires = firesAt(level, leaves);
            Incoming.LOG.info("BLASTBENCH MISSILE in the air: fire near the foliage on the ground in 6 m - {}", fires);
            h.assertTrue(fires >= 4, "explosion at 6 m above the ground: fire near the foliage " + fires);
        });
    }

    /** A pillar of three blocks on a beam at an angle {@code a} in {@code d} m from {@code at}. */
    private static void column(ServerLevel level, Vec3 at, double a, double d, BlockState state) {
        BlockPos p = BlockPos.containing(at.x + Math.cos(a) * d, at.y, at.z + Math.sin(a) * d);
        for (int y = 0; y < 3; y++) level.setBlock(p.above(y), state, 2);
    }

    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_fire_drone", skyAccess = true, manualOnly = true)
    public static void droneFuelIgnitesOnlyInFireball(GameTestHelper h) {
        fireTest(h, WeaponType.DRONE);
    }

    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_fire_missile", skyAccess = true, manualOnly = true)
    public static void missileFireballSparesSolidWood(GameTestHelper h) {
        fireTest(h, WeaponType.MISSILE);
    }

    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_fire_rocket", skyAccess = true, manualOnly = true)
    public static void rocketWithoutFuelLightsOnlyThinFuelBesideIt(GameTestHelper h) {
        fireTest(h, WeaponType.ROCKET);
    }

}
