package ua.zentix.explosions;

import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.OwnExplosions;
import ua.zentix.blast.run.Blasts;
import ua.zentix.blast.run.Takeover;

/** Explosions of other mods by their own classes: put their jars and what they need into {@code run/gametest/mods}; without them the tests pass over. */
@GameTestHolder(WorldExplosions.ID)
@PrefixGameTestTemplate(false)
public final class OtherModsGameTests {
    private static final String CANNONS = "createbigcannons", POINT_BLANK = "pointblank", DIESEL = "createdieselgenerators",
            SUPPLEMENTARIES = "supplementaries", WARFARE = "superbwarfare", ENGINEERING = "immersiveengineering";

    /** Point Blank counts its explosions by code of its own and sends no event. */
    @GameTest(template = "pad", batch = "point_blank", timeoutTicks = 4000)
    public static void aGrenadeOfPointBlankIsTaken(GameTestHelper t) {
        with(t, POINT_BLANK, true, (level, at) -> {
            grenade(level, at);
            t.assertTrue(PointBlank.shown(), "its own picture is still sent");
        });
    }

    private static void grenade(ServerLevel level, Vec3 at) throws ReflectiveOperationException {
        Item grenade = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(POINT_BLANK, "grenade"));
        Entity thrown = new Marker(EntityType.MARKER, level);
        thrown.setPos(at);
        grenade.getClass().getMethod("explodeProjectile", Entity.class).invoke(grenade, thrown);
    }

    /** Its author lets no cat come to harm; a pig beside it is not spared. */
    @GameTest(template = "pad", batch = "point_blank_cat", timeoutTicks = 4000)
    public static void aGrenadeOfPointBlankSparesACat(GameTestHelper t) {
        Mob[] beside = new Mob[2];
        with(t, POINT_BLANK, true, (level, at) -> {
            for (int i = 0; i < 2; i++) {
                beside[i] = (i == 0 ? EntityType.CAT : EntityType.PIG).create(level);
                beside[i].setPos(at.add(i == 0 ? 1.5 : -1.5, 0, 0));
                beside[i].setNoAi(true);
                level.addFreshEntity(beside[i]);
            }
            grenade(level, at);
        }, () -> {
            t.assertTrue(beside[0].isAlive() && beside[0].getHealth() == beside[0].getMaxHealth(), "the cat is hurt by " + beside[0].getLastDamageSource());
            t.assertTrue(beside[1].getHealth() < beside[1].getMaxHealth(), "the pig is not hurt");
        });
    }

    @GameTest(template = "pad", batch = "cannon_shell", timeoutTicks = 4000)
    public static void aCannonsShellIsTaken(GameTestHelper t) {
        with(t, CANNONS, true, (level, at) -> {
            t.assertTrue(Takeover.took(cannon("munitions.ShellExplosion", level, at, 4)), "not taken");
            t.assertTrue(Arrays.stream(Class.forName("rbasamoyai.createbigcannons.CreateBigCannons").getDeclaredMethods()).anyMatch(m -> m.getName().contains("zentix_explosions$shown")), "its own cloud is still sent");
        });
    }

    @GameTest(template = "pad", batch = "cannon_hit", timeoutTicks = 4000)
    public static void aCannonsShotThatStrikesIsNoCharge(GameTestHelper t) {
        with(t, CANNONS, false, (level, at) -> t.assertTrue(!Takeover.took(cannon("munitions.ImpactExplosion", level, at, 2)), "taken"));
    }

    /** Whoever forbids a cannon's shell to touch the world says so by an event of its author's, not by the game's: nothing breaks, near or far. */
    @GameTest(template = "pad", batch = "cannon_barred", timeoutTicks = 4000)
    public static void aShellForbiddenToHarmTheWorldDoesNot(GameTestHelper t) {
        BlockPos[] place = new BlockPos[1];
        with(t, CANNONS, false, (level, at) -> {
            place[0] = BlockPos.containing(at);
            level.setBlockAndUpdate(place[0].east(3), Blocks.GLASS.defaultBlockState());
            Consumer<Event> no = e -> ((ICancellableEvent) e).setCanceled(true);
            hear(Class.forName("rbasamoyai.createbigcannons.events.ProjectileDamageEvent").asSubclass(Event.class), no);
            try {
                t.assertTrue(!Takeover.took(cannon("munitions.ShellExplosion", level, at, 6)), "taken");
            } finally {
                NeoForge.EVENT_BUS.unregister(no);
            }
        }, () -> {
            for (BlockPos p : BlockPos.betweenClosed(place[0].offset(-4, -1, -4), place[0].offset(4, -1, 4))) t.assertTrue(!t.getLevel().getBlockState(p).isAir(), "a block went");
            t.assertTrue(t.getLevel().getBlockState(place[0].east(3)).is(Blocks.GLASS), "the glass went");
        });
    }

    /** The bus forgets a listener by the very object it was given. */
    @SuppressWarnings("unchecked")
    private static <E extends Event> void hear(Class<E> event, Consumer<Event> by) {
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, event, (Consumer<E>) (Consumer<?>) by);
    }

    /** A cannon ball breaks what it hits and no more. */
    @GameTest(template = "pad", batch = "cannon_ball", timeoutTicks = 4000)
    public static void aCannonBallIsNoCharge(GameTestHelper t) {
        with(t, SUPPLEMENTARIES, false, (level, at) -> {
            Class<?> ball = Class.forName("net.mehvahdjukaar.supplementaries.common.misc.explosion.CannonBallExplosion");
            Constructor<?> make = Arrays.stream(ball.getConstructors()).filter(c -> c.getParameterCount() == 9).findFirst().orElseThrow();
            Explosion x = (Explosion) make.newInstance(level, null, at.x, at.y, at.z, BlockPos.containing(at).below(), 20f, 3f, null);
            x.explode();
            t.assertTrue(!x.getToBlow().isEmpty(), "its own blocks are taken from it");
            x.finalizeExplosion(false);
        });
    }

    /** Every place of a powder trail goes off as an explosion of its own. */
    @GameTest(template = "pad", batch = "powder", timeoutTicks = 4000)
    public static void aTrailOfPowderIsNoCharge(GameTestHelper t) {
        with(t, SUPPLEMENTARIES, false, (level, at) -> Class.forName("net.mehvahdjukaar.supplementaries.common.misc.explosion.GunpowderExplosion")
                .getMethod("explode", ServerLevel.class, BlockPos.class).invoke(null, level, BlockPos.containing(at)));
    }

    /** It breaks its blocks itself before anyone hears of it: taken, the place would go twice. */
    @GameTest(template = "pad", batch = "warfare", timeoutTicks = 4000)
    public static void aShellOfSuperbWarfareKeepsItsOwn(GameTestHelper t) {
        with(t, WARFARE, false, (level, at) -> {
            Explosion x = (Explosion) Class.forName("com.atsuishio.superbwarfare.tools.CustomExplosion")
                    .getConstructor(Level.class, Entity.class, float.class, double.class, double.class, double.class, float.class, Explosion.BlockInteraction.class)
                    .newInstance(level, null, 50f, at.x, at.y, at.z, 4f, Explosion.BlockInteraction.DESTROY);
            x.explode();
            x.finalizeExplosion(false);
        });
    }

    /** It adds half of its blocks after it has told of them. */
    @GameTest(template = "pad", batch = "barrel", timeoutTicks = 4000)
    public static void aPowderBarrelKeepsItsOwn(GameTestHelper t) {
        with(t, ENGINEERING, false, (level, at) -> {
            Explosion x = (Explosion) Class.forName("blusunrize.immersiveengineering.common.util.DirectionalMiningExplosion")
                    .getConstructor(Level.class, Entity.class, double.class, double.class, double.class, boolean.class).newInstance(level, null, at.x, at.y, at.z, false);
            x.explode();
            x.finalizeExplosion(false);
        });
    }

    /**
     * Its fuel burns by a chain of its own: every explosion takes one block of fuel beside its middle and sets the next one off there. Taken or not, the chain
     * goes the same way and stops at the same place: in the plain game too 22 explosions leave 4 of these 25 blocks, on stone and on dirt.
     */
    @GameTest(template = "pad", batch = "fuel_pool", timeoutTicks = 4000)
    public static void aPoolOfFuelBurnsAsItsAuthorHasIt(GameTestHelper t) {
        pool(t, 3000, 22, 4);
    }

    /** Its way over the pool depends on the sign of the coordinates: here the plain game's 25 explosions leave one block. */
    @GameTest(template = "pad", batch = "fuel_pool_west", timeoutTicks = 4000)
    public static void aPoolOfFuelInTheWestToo(GameTestHelper t) {
        pool(t, -3000, 25, 1);
    }

    private static void pool(GameTestHelper t, int place, int explosions, int stays) {
        if (!ModList.get().isLoaded(DIESEL)) {
            t.succeed();
            return;
        }
        ServerLevel level = t.getLevel();
        Block fuel = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(DIESEL, "gasoline"));
        BlockPos o = new BlockPos(place, 100, place);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
        int[] blasts = new int[1];
        int before = Blasts.ALL.runs;
        Consumer<ExplosionEvent.Detonate> count = e -> {
            if (!OwnExplosions.is(e.getExplosion()) && e.getExplosion().center().distanceTo(o.getCenter()) < 20) blasts[0]++;
        };
        t.startSequence().thenWaitUntil(() -> t.assertTrue(level.isPositionEntityTicking(o), "the place is loading")).thenExecute(() -> {
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, -5, -6), o.offset(10, -1, 10))) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
            for (BlockPos p : BlockPos.betweenClosed(o.offset(0, -1, 0), o.offset(4, -1, 4))) level.setBlockAndUpdate(p, fuel.defaultBlockState());
            NeoForge.EVENT_BUS.addListener(count);
            level.explode(null, o.getX() + 2.5, o.getY(), o.getZ() + 2.5, 3, Level.ExplosionInteraction.MOB);
        }).thenIdle(100).thenExecute(() -> {
            NeoForge.EVENT_BUS.unregister(count);
            int left = 0;
            for (BlockPos p : BlockPos.betweenClosed(o.offset(0, -1, 0), o.offset(4, -1, 4))) if (level.getFluidState(p).isSource()) left++;
            t.assertTrue(Blasts.ALL.runs - before == blasts[0], "ours: " + (Blasts.ALL.runs - before) + " of " + blasts[0]);
            t.assertTrue(blasts[0] == explosions && left == stays, blasts[0] + " explosions left " + left + " blocks of fuel");
        }).thenSucceed();
    }

    private interface Goes {
        void off(ServerLevel level, Vec3 at) throws ReflectiveOperationException;
    }

    /** An explosion of the cannons through the call their projectiles make. */
    private static Explosion cannon(String name, ServerLevel level, Vec3 at, float power) throws ReflectiveOperationException {
        String mod = "rbasamoyai.createbigcannons.";
        for (Constructor<?> c : Class.forName(mod + name).getConstructors()) {
            boolean lights = c.getParameterCount() == 10;
            if (!lights && c.getParameterCount() != 9) continue;
            Explosion x = (Explosion) (lights ? c.newInstance(level, (Entity) null, (DamageSource) null, at.x, at.y, at.z, power, power, false, Explosion.BlockInteraction.DESTROY)
                    : c.newInstance(level, (Entity) null, (DamageSource) null, at.x, at.y, at.z, power, power, Explosion.BlockInteraction.DESTROY));
            Class.forName(mod + "CreateBigCannons").getMethod("handleCustomExplosion", Level.class, Explosion.class).invoke(null, level, x);
            return x;
        }
        throw new NoSuchMethodException(name);
    }

    private static void with(GameTestHelper t, String mod, boolean ours, Goes goes) {
        with(t, mod, ours, goes, () -> {});
    }

    private static void with(GameTestHelper t, String mod, boolean ours, Goes goes, Runnable after) {
        if (!ModList.get().isLoaded(mod)) {
            t.succeed();
            return;
        }
        ServerLevel level = t.getLevel();
        BlockPos at = ExplosionGameTests.floor(t, Blocks.DIRT);
        int before = Blasts.ALL.runs;
        t.startSequence().thenWaitUntil(() -> t.assertTrue(level.isPositionEntityTicking(at), "the place is loading")).thenExecute(() -> {
            try {
                goes.off(level, Vec3.atBottomCenterOf(at).add(0, .1, 0));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }).thenIdle(20).thenExecute(() -> t.assertTrue(ours == Blasts.ALL.runs > before, Blasts.ALL.runs - before + " blasts of ours")).thenExecute(after).thenSucceed();
    }
}
