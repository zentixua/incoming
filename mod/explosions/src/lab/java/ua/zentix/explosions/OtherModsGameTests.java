package ua.zentix.explosions;

import java.lang.reflect.Constructor;
import java.util.Arrays;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.blast.run.Blasts;
import ua.zentix.blast.run.Takeover;

/** Explosions of other mods by their own classes: put their jars and what they need into {@code run/gametest/mods}; without them the tests pass over. */
@GameTestHolder(WorldExplosions.ID)
@PrefixGameTestTemplate(false)
public final class OtherModsGameTests {
    private static final String CANNONS = "createbigcannons", POINT_BLANK = "pointblank";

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
            t.assertTrue(beside[0].isAlive() && beside[0].getHealth() == beside[0].getMaxHealth(), "the cat is hurt");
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
