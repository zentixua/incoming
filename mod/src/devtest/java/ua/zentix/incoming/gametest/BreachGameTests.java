package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.registry.ModDataMaps;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.BreachModel;
import ua.zentix.incoming.warhead.Warheads;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * breach of the slab by an applied charge (FM 5-250, {@link BreachModel}; complaint 23.10: a rocket on the bridge deck a meter of stone
 *  over the river and across the stadium field above the room left a hole in the block). A slab of stone above a void: thinner than the breach radius
 *  is a hole according to the law, thicker is not broken (only the crater on top). The soil is a half-space - a regular crater
 * ({@code BlastGameTests.craterTest}): there is no void underneath - there is no breach.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BreachGameTests {
    /** Middle of the “range” platform: upper floor block (floor – 11 layers, y 1…11 pads). */
    private static final BlockPos TOP = new BlockPos(32, 11, 32);
    /** The half-width of the slab and the voids underneath it, blocks: beyond the breach radius of any warhead. */
    private static final int HALF = 8;

    private BreachGameTests() {}

    /**
     * A slab of stone with a thickness of {@code thickness} (top - {@link #TOP}) above the void in the 3 block; impact of the warhead
     * {@code weapon} in the middle of the plate: the rocket - with its nose on the edge (a point on the upper edge), Shahed - at the aiming point (half a block
     *  in the upper block, like {@code Target}). Stone penetration radius - R; the path from the face to the bottom of the slab is no longer than R: the hole
     *  on the bottom face is a circle with radius √(R² − t²).
     */
    private static void slab(GameTestHelper h, WeaponType weapon, int thickness, boolean breaks) {
        slab(h, weapon, Blocks.STONE.defaultBlockState(), thickness, breaks, true);
    }

    /**
     * The same with a slab from the {@code block} block. The support that the server sends to the client in the explosion package ({@link Warheads#support}:
     *  picture of the target - a slab above the void or a support) - the same result: the slab is there and only where the breach rays demolish it,
     *  as thick as a slab (front review F: the client measured the slab with his rule and showed the breach where the server did not break through).
     * Without {@code blast} - only a support: on the boards, the wave breaks what is further than the breach (their pressure-impulse curve), and the demolished
     *  cannot be distinguished from the broken one; the support beam is the same {@code SlabBreach.march} as the stone breaker with {@code blast}.
     */
    private static void slab(GameTestHelper h, WeaponType weapon, BlockState block, int thickness, boolean breaks, boolean blast) {
        ServerLevel level = h.getLevel();
        boolean debris = IncomingConfig.SERVER.debrisStay.get();
        IncomingConfig.SERVER.debrisStay.set(false);
        StrikeGameTests.afterTest(h, () -> IncomingConfig.SERVER.debrisStay.set(debris));
        BlockPos top = h.absolutePos(TOP);
        int bottom = top.getY() - thickness + 1;
        for (BlockPos p : BlockPos.betweenClosed(top.offset(-HALF - 1, -thickness + 1, -HALF - 1), top.offset(HALF + 1, 0, HALF + 1))) {
            level.setBlock(p, block, Block.UPDATE_CLIENTS);
        }
        for (BlockPos p : BlockPos.betweenClosed(top.offset(-HALF, -thickness - 2, -HALF), top.offset(HALF, -thickness, HALF))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        double tnt = weapon.spec().charge();
        BreachModel.Material material = ModDataMaps.Penetrability.of(block).breaching();
        h.assertTrue(material != null, "the block does not have a breach group: " + block);
        double r = material.radius(tnt, BreachModel.UNTAMPED) / ModDataMaps.Penetrability.of(block).thickness();
        h.assertTrue(breaks == r > thickness, String.format(Locale.ROOT, "check empty: R %.2f m, plate %d m", r, thickness));
        Vec3 at = weapon == WeaponType.MISSILE ? Vec3.atBottomCenterOf(top.above()) : Vec3.atCenterOf(top);
        // package support - before the explosion: the package leaves before the rays
        S2C.Blast.Support support = Warheads.support(level, at, tnt, S2C.Blast.DOWN, null).orElse(null);
        h.assertTrue(support != null, "the charge is at the edge of the plate, but there is no support in the package");
        h.assertTrue(!support.loose(), "slab - not loose");
        h.assertTrue(breaks == support.slab() > 0, String.format(Locale.ROOT, "package support: plate %.2f m, and breach %s", support.slab(), breaks));
        if (breaks) {
            h.assertTrue(Math.abs(support.slab() - thickness) < 0.15, String.format(Locale.ROOT, "thickness in package %.2f m, plate %d m", support.slab(), thickness));
            h.assertTrue(Math.abs(support.breach() - r) < 0.01, String.format(Locale.ROOT, "breach radius in the package %.2f m, law %.2f m", support.breach(), r));
        }
        if (!blast) {
            h.succeed();
            return;
        }
        // what the charge itself takes: seconds later a stone it threw up may come down and knock the thin block under the crater out (one blast in ten)
        Set<BlockPos> taken = new HashSet<>();
        Consumer<ExplosionEvent.Detonate> onBlast = e -> {
            if (e.getLevel() == level && e.getExplosion().center().distanceTo(at) < 3) taken.addAll(e.getAffectedBlocks());
        };
        NeoForge.EVENT_BUS.addListener(onBlast);
        StrikeGameTests.afterTest(h, () -> NeoForge.EVENT_BUS.unregister(onBlast));
        Warheads.detonate(level, weapon, at, null, null);
        double hole = breaks ? Math.sqrt(r * r - thickness * thickness) : 0;
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "hit queue is not empty");
            int gone = 0, missed = 0, far = 0, bottomGone = 0, later = 0;
            for (int dx = -HALF; dx <= HALF; dx++) {
                for (int dz = -HALF; dz <= HALF; dz++) {
                    // the closest point of the block to the impact axis in plan
                    double near = Math.hypot(Math.max(Math.abs(dx) - 0.5, 0), Math.max(Math.abs(dz) - 0.5, 0));
                    for (int y = bottom; y <= top.getY(); y++) {
                        BlockPos p = new BlockPos(top.getX() + dx, y, top.getZ() + dz);
                        if (!taken.contains(p)) {
                            if (level.getBlockState(p).isAir()) later++;
                            // on the lower edge inside the breach circle - must be demolished; half block reserve: 1352 beam at the edge
                            //  holes lie through ~0,3 m, and in the corner of the block, which extends tens of centimeters into the circle,
                            //  the beam may not reach
                            if (breaks && y == bottom && near <= hole - 0.5) missed++;
                            continue;
                        }
                        h.assertTrue(level.getBlockState(p).isAir(), "taken by the charge and still there: " + p.toShortString());
                        gone++;
                        if (y == bottom) bottomGone++;
                        // beyond the radius of the breach (and the crater in the stone) nothing was demolished: the span stands
                        if (near > Math.max(hole, r) + 0.6) far++;
                    }
                }
            }
            String got = String.format(Locale.ROOT, "%s (%.0f kg) on the slab %d m: R %.2f m, hole at the bottom r %.2f m; demolished %d, on the lower edge of %d, "
                    + "not demolished in circle %d, demolished behind it %d, by falling stones %d", weapon, tnt, thickness, r, hole, gone, bottomGone, missed, far, later);
            Incoming.LOG.info("BLASTBENCH breach {}", got);
            h.assertTrue(gone > 0, "the charge took nothing: " + got);
            h.assertTrue(far == 0, got);
            // a stone the charge threw up knocks out one block at the most: more would be a fall of the slab itself
            h.assertTrue(later <= gone, got);
            if (breaks) {
                h.assertTrue(missed == 0, got);
            } else {
                h.assertTrue(bottomGone == 0, got);
            }
        });
    }

    /** Rocket (150 kg): a meter of stone above the void - a hole from below ~5 m across (bridge deck, complaint 23.10). */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_breach_missile", skyAccess = true)
    public static void missileBreachesMetreOfStone(GameTestHelper h) {
        slab(h, WeaponType.MISSILE, 1, true);
    }

    /** Rocket: three meters of stone are held above the void (R 2,7 m) - a crater on top, a whole below. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_breach_missile_thick", skyAccess = true, manualOnly = true)
    public static void missileDoesNotBreachThreeMetres(GameTestHelper h) {
        slab(h, WeaponType.MISSILE, 3, false);
    }

    /** Shahed (50 kg): a meter of stone is broken (R 1,75 m). */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_breach_drone", skyAccess = true, manualOnly = true)
    public static void droneBreachesMetreOfStone(GameTestHelper h) {
        slab(h, WeaponType.DRONE, 1, true);
    }

    /** A full plank block depicts boarding, not a solid metre of timber. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_breach_drone_planks", skyAccess = true, manualOnly = true)
    public static void droneBreachesBoardedRoof(GameTestHelper h) {
        slab(h, WeaponType.DRONE, Blocks.OAK_PLANKS.defaultBlockState(), 1, true, false);
    }

    /** Grad breaches a boarded roof; its client support reports the same opening. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_breach_rocket_planks", skyAccess = true, manualOnly = true)
    public static void rocketBreachesBoardedRoof(GameTestHelper h) {
        slab(h, WeaponType.ROCKET, Blocks.OAK_PLANKS.defaultBlockState(), 1, true, false);
    }

    /** Four brick layers are a metre of brick as the destruction library counts them (0.25 m each): thicker than Grad's 0.77 m breach radius. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_breach_rocket_thick", skyAccess = true, manualOnly = true)
    public static void rocketCannotBreachFourBrickLayers(GameTestHelper h) {
        slab(h, WeaponType.ROCKET, Blocks.BRICKS.defaultBlockState(), 4, false, true);
    }

    /** Shahed: they hold two meters of stone. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_breach_drone_thick", skyAccess = true, manualOnly = true)
    public static void droneDoesNotBreachTwoMetres(GameTestHelper h) {
        slab(h, WeaponType.DRONE, 2, false);
    }
}
