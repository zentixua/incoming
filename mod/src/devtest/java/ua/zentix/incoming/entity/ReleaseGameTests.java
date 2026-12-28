package ua.zentix.incoming.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.guidance.BombDrop;
import ua.zentix.incoming.registry.ModEntities;

/** What clients are told of a bomb and a spent booster leaving their carriers ({@link Release}); how they are drawn: {@code ReleaseTest}. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReleaseGameTests {
    private ReleaseGameTests() {}

    @GameTest(template = "range", timeoutTicks = 60, batch = "release", skyAccess = true, manualOnly = true)
    public static void bombIsSentWithItsPlaceInTheBay(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 start = Vec3.atCenterOf(h.absolutePos(new BlockPos(32, 11, 12)));
        BomberEntity plane = ModEntities.BOMBER.get().create(level);
        // inside the release line already: it drops on its first tick
        plane.launch(start, start.add(0, 0, 140), null, null);
        Vec3 before = plane.position();
        level.addFreshEntity(plane);
        BunkerBusterEntity[] bomb = {null};
        h.onEachTick(() -> {
            if (bomb[0] != null) return;
            var found = level.getEntitiesOfClass(BunkerBusterEntity.class, new AABB(before, before).inflate(40));
            if (found.isEmpty()) return;
            BunkerBusterEntity b = bomb[0] = found.getFirst();
            Release r = sent(b);
            h.assertTrue(b.phaseAge() == 0 && r != null && r.carrier() == plane.getId(), "the bomb does not name its B-2: " + r);
            near(h, "the server's drop", before.add(0, -BombDrop.DROP_BELOW, 0), b.position());
            near(h, "the place of the drop", b.position(), r.at());
            near(h, "the B-2 at the drop", before, r.from());
            near(h, "the step after it", plane.position(), before.add(r.velocity()));
            near(h, "its speed from the first moment", r.velocity(), b.velocity());
            near(h, "in the bay", before.add(0, -1.4, 0), r.beside(0));
            near(h, "seen from afar at the same moment", plane.position().add(0, -1.4, 0), b.seenPosition());
        });
        h.succeedWhen(() -> h.assertTrue(bomb[0] != null, "no bomb"));
    }

    @GameTest(template = "range", timeoutTicks = 20, batch = "release", skyAccess = true, manualOnly = true)
    public static void boosterIsSentWithItsMissile(GameTestHelper h) {
        boosterIsSent(h, ModEntities.CRUISE_MISSILE.get().create(h.getLevel()));
    }

    @GameTest(template = "range", timeoutTicks = 20, batch = "release", skyAccess = true, manualOnly = true)
    public static void boosterIsSentWithItsJetShahed(GameTestHelper h) {
        boosterIsSent(h, ModEntities.SHAHED_238.get().create(h.getLevel()));
    }

    private static void boosterIsSent(GameTestHelper h, StrikeProjectile carrier) {
        ServerLevel level = h.getLevel();
        Vec3 at = Vec3.atCenterOf(h.absolutePos(new BlockPos(32, 30, 32)));
        carrier.moveTo(at.x, at.y, at.z, 0, 0);
        carrier.xo = at.x;
        carrier.yo = at.y;
        carrier.zo = at.z - 3.5;
        carrier.separate(level);
        var found = level.getEntitiesOfClass(SpentBoosterEntity.class, new AABB(at, at).inflate(10));
        h.assertTrue(found.size() == 1, "boosters: " + found.size());
        SpentBoosterEntity b = found.getFirst();
        Release r = sent(b);
        h.assertTrue(b.weapon() == carrier.weapon(), "a booster of " + b.weapon());
        h.assertTrue(r != null && r.carrier() == carrier.getId(), "the booster does not name its carrier: " + r);
        near(h, "its place", b.position(), r.at());
        near(h, "the carrier's place", at, r.from());
        near(h, "the carrier's step", new Vec3(0, 0, 3.5), r.velocity());
        b.discard();
        h.succeed();
    }

    /** As the spawn's entity data carries it. */
    @Nullable
    private static Release sent(Entity e) {
        for (SynchedEntityData.DataValue<?> v : e.getEntityData().getNonDefaultValues()) {
            if (v.value() instanceof CompoundTag tag) return Release.load(tag);
        }
        return null;
    }

    private static void near(GameTestHelper h, String what, Vec3 expected, Vec3 is) {
        h.assertTrue(expected.distanceTo(is) < 0.1, what + ": expected " + expected + ", is " + is);
    }
}
