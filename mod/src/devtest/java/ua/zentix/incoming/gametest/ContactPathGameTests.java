package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.registry.ModDataMaps.Penetrability;
import ua.zentix.incoming.strike.Article;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.ContactPath;

import java.util.Locale;

/**
 * Where an impact-fuzed warhead goes off after its first block contact ({@link ContactPath}): the nose moves on through
 * blocks by Young's law, the charge rides behind it, and the fuze functions once it meets matter. Boards and glass let the
 * charges into the room behind; masonry stops every body in the wall.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ContactPathGameTests {
    private ContactPathGameTests() {}

    private static ContactPath.Burst burst(GameTestHelper h, WeaponType weapon, Vec3 contact, Vec3 dir) {
        Article a = weapon.spec().striker().article();
        ContactPath.Burst b = ContactPath.burst(h.getLevel(), a, weapon.spec().fuze(), h.absoluteVec(contact), dir, a.impact().speed());
        Incoming.LOG.info("CONTACTBENCH {} from {} -> {} holed {}", weapon, contact, h.relativeVec(b.at()), b.holed().size());
        return b;
    }

    private static void fill(GameTestHelper h, Block block, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (BlockPos p : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) h.getLevel().setBlock(h.absolutePos(p), block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /**
     * A plank roof (0.04 m of boards): the missile's guidance section pierces it and its charge goes off below; the
     * Shahed's charge crosses the boards while its fuze functions and the Grad's nose fuze bursts it just past them; the
     * light, slow Lancet stops in the boards and goes off in the roof.
     */
    @GameTest(template = "range", timeoutTicks = 20, batch = "contact_path", skyAccess = true, manualOnly = true)
    public static void plankRoofLetsEveryBodyIntoTheRoom(GameTestHelper h) {
        fill(h, Blocks.OAK_PLANKS, 28, 16, 28, 36, 16, 36);
        Vec3 down = new Vec3(0.3, -1, 0).normalize();
        BlockPos roof = h.absolutePos(new BlockPos(32, 16, 32));
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE}) {
            ContactPath.Burst b = burst(h, w, new Vec3(32.5, 17, 32.5), down);
            h.assertTrue(h.relativeVec(b.at()).y < 16, w + " went off on the roof: " + h.relativeVec(b.at()));
            h.assertTrue(b.holed().contains(roof), w + " hole: " + b.holed());
        }
        ContactPath.Burst lancet = burst(h, WeaponType.LOITER, new Vec3(32.5, 17, 32.5), down);
        double y = h.relativeVec(lancet.at()).y;
        h.assertTrue(y >= 16 && y < 17 && lancet.holed().isEmpty(), "lancet went off at y " + y + ", holed " + lancet.holed());
        h.succeed();
    }

    /** A brick wall (0.25 m) stops a drone, a Lancet and a Grad inside it: their charges go off in the wall, nothing holed. */
    @GameTest(template = "range", timeoutTicks = 20, batch = "contact_path", skyAccess = true, manualOnly = true)
    public static void brickWallStopsContactFuzes(GameTestHelper h) {
        fill(h, Blocks.BRICKS, 30, 12, 28, 30, 16, 36);
        Vec3 east = new Vec3(1, -0.2, 0).normalize();
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.LOITER, WeaponType.ROCKET}) {
            ContactPath.Burst b = burst(h, w, new Vec3(30 - 1e-5, 14.5, 32.5), east);
            double x = h.relativeVec(b.at()).x;
            h.assertTrue(x >= 30 && x < 31, String.format(Locale.ROOT, "%s burst outside the wall: x %.3f", w, x));
            h.assertTrue(b.holed().isEmpty(), w + " holed " + b.holed());
        }
        h.succeed();
    }

    /**
     * The missile's guidance section ahead of its charge pierces boards but crushes on a one-brick wall: the charge goes
     * off in the wall; a 0.2 m concrete wall it pierces, and the charge goes off beyond it.
     */
    @GameTest(template = "range", timeoutTicks = 20, batch = "contact_path", skyAccess = true, manualOnly = true)
    public static void missileStopsInABrickWallAndPiercesThinConcrete(GameTestHelper h) {
        fill(h, Blocks.BRICKS, 30, 12, 28, 30, 16, 32);
        fill(h, Blocks.GRAY_CONCRETE, 30, 12, 34, 30, 16, 36);
        Vec3 east = new Vec3(1, -0.2, 0).normalize();
        ContactPath.Burst brick = burst(h, WeaponType.MISSILE, new Vec3(30 - 1e-5, 14.5, 30.5), east);
        double x = h.relativeVec(brick.at()).x;
        h.assertTrue(x >= 30 && x < 31, "missile burst outside the brick wall: " + h.relativeVec(brick.at()));
        ContactPath.Burst concrete = burst(h, WeaponType.MISSILE, new Vec3(30 - 1e-5, 14.5, 35.5), east);
        h.assertTrue(h.relativeVec(concrete.at()).x > 31 && concrete.holed().contains(h.absolutePos(new BlockPos(30, 14, 35))),
                "missile at concrete went off at " + h.relativeVec(concrete.at()) + ", holed " + concrete.holed());
        h.succeed();
    }

    /** A window (glass, 0.008 m) lets a drone through into the room. */
    @GameTest(template = "range", timeoutTicks = 20, batch = "contact_path", skyAccess = true, manualOnly = true)
    public static void windowLetsTheDroneIn(GameTestHelper h) {
        fill(h, Blocks.GLASS, 30, 14, 32, 30, 14, 32);
        fill(h, Blocks.GLASS_PANE, 30, 14, 30, 30, 14, 30);
        Vec3 east = new Vec3(1, -0.05, 0).normalize();
        ContactPath.Burst glass = burst(h, WeaponType.DRONE, new Vec3(30 - 1e-5, 14.5, 32.5), east);
        h.assertTrue(h.relativeVec(glass.at()).x > 31, "drone went off at the window: " + h.relativeVec(glass.at()));
        ContactPath.Burst pane = burst(h, WeaponType.DRONE, new Vec3(30.4375 - 1e-5, 14.5, 30.5), east);
        h.assertTrue(h.relativeVec(pane.at()).x > 30.5625, "drone went off at the pane: " + h.relativeVec(pane.at()));
        h.succeed();
    }

    /** Concrete (0.2 m reinforced) also stops the contact fuzes in the wall. */
    @GameTest(template = "range", timeoutTicks = 20, batch = "contact_path", skyAccess = true, manualOnly = true)
    public static void concreteWallStopsContactFuzes(GameTestHelper h) {
        fill(h, Blocks.GRAY_CONCRETE, 30, 12, 28, 30, 16, 36);
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.ROCKET}) {
            ContactPath.Burst b = burst(h, w, new Vec3(30 - 1e-5, 14.5, 32.5), new Vec3(1, -0.2, 0).normalize());
            double x = h.relativeVec(b.at()).x;
            h.assertTrue(x >= 30 && x < 31, String.format(Locale.ROOT, "%s burst outside the wall: x %.3f", w, x));
        }
        h.succeed();
    }

    /**
     * Wood without an entry and without a block entity (a vanilla ladder here, other mods' boards in play) is the shipped
     * planks entry, read from the data map; a chest (a block entity) and the bookshelf's own entry stay solid metres.
     */
    @GameTest(template = "range", timeoutTicks = 20, batch = "contact_path", skyAccess = true, manualOnly = true)
    public static void unmappedWoodIsPlanks(GameTestHelper h) {
        Penetrability planks = Penetrability.find(Blocks.OAK_PLANKS.defaultBlockState());
        h.assertTrue(Penetrability.find(Blocks.LADDER.defaultBlockState()) == null, "the ladder has an entry: pick another unmapped axe block");
        h.assertTrue(planks != null && planks.equals(Penetrability.of(Blocks.LADDER.defaultBlockState())), "ladder " + Penetrability.of(Blocks.LADDER.defaultBlockState()) + ", planks " + planks);
        h.assertTrue(Penetrability.of(Blocks.CHEST.defaultBlockState()).equals(Penetrability.OTHER), "chest " + Penetrability.of(Blocks.CHEST.defaultBlockState()));
        h.assertTrue(Penetrability.of(Blocks.BOOKSHELF.defaultBlockState()).thickness() == 1, "bookshelf " + Penetrability.of(Blocks.BOOKSHELF.defaultBlockState()));
        h.succeed();
    }
}
