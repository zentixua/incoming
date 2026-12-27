package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.entity.BomberEntity;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.UUID;

/**
 * The departing B-2 past its in-world egress stays off-world: over another player's ticking chunks it re-entered, parked
 * again on its next tick and respawned on clients every tick (flicker over that player's area, release audit #886).
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BomberDepartureGameTests {
    private static final BlockPos START = new BlockPos(32, 11, 12);

    private BomberDepartureGameTests() {}

    @GameTest(template = "range", timeoutTicks = 100, batch = "bomber_departure", skyAccess = true, manualOnly = true)
    public static void departedBomberStaysOffWorldOverTickingChunks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 start = Vec3.atCenterOf(h.absolutePos(START));
        Vec3 far = start.add(0, 0, 3000);
        UUID owner = UUID.randomUUID();
        BomberEntity approaching = ModEntities.BOMBER.get().create(level);
        approaching.launch(start, far, null, owner);
        BomberEntity departing = ModEntities.BOMBER.get().create(level);
        departing.launch(start, far, null, owner);
        departing.recall(level);
        // the same B-2 one tick past its in-world egress, as the off-world copy a park makes
        CompoundTag tag = new CompoundTag();
        h.assertTrue(departing.save(tag), "B-2 did not save");
        tag.putInt("phase_age", WeaponSpec.BUNKER.airframe().handling().bombing().egressTicks() + 1);
        BomberEntity departed = (BomberEntity) EntityType.create(tag, level).orElseThrow();
        approaching.markVirtual();
        departed.markVirtual();
        StrikeGameTests.afterTest(h, () -> {
            approaching.discard();
            departing.discard();
            departed.discard();
        });
        h.succeedWhen(() -> {
            // the approaching B-2 at the same place may enter: the chunks along its path tick
            h.assertTrue(approaching.canMaterialize(level), "chunks along the path do not tick yet");
            h.assertTrue(departed.hasReleased() && departed.phaseAge() > 0, "copy lost its departure: age " + departed.phaseAge());
            h.assertFalse(departed.canMaterialize(level), "departed B-2 re-enters the world over ticking chunks");
        });
    }
}
