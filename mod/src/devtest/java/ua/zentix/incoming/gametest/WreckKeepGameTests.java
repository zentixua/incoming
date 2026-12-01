package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.entity.DebrisEntity;
import ua.zentix.incoming.entity.WreckPart;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.DebrisSpawner;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;

/** Kept wrecks (review #855): written to their chunk once lying, never while flying; they do not silence later blasts. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WreckKeepGameTests {
    private WreckKeepGameTests() {}

    /**
     * A kept wreck must be written into the chunk: ModEntities.DEBRIS is noSave(), so Entity.saveAsPassenger returns false and every
     * "lying" part disappears on chunk unload or world reload, against the guide ("stay where they land as a wreck").
     */
    @GameTest(template = "range", timeoutTicks = 60, batch = "wreck_save", skyAccess = true)
    public static void keptWreckIsSaved(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos floor = h.absolutePos(new BlockPos(16, 15, 16));
        level.setBlock(floor, Blocks.DIRT.defaultBlockState(), 2);
        DebrisEntity part = DebrisEntity.wreck(level, floor.above(2).getCenter(), WreckPart.DRONE_PROP, 0, new Vec3(0, -0.2, 0))
                .under(StrikeRules.ALL, null);
        level.addFreshEntity(part);
        StrikeGameTests.afterTest(h, part::discard);
        h.assertFalse(part.shouldBeSaved(), "a part in flight is saved");
        h.succeedWhen(() -> {
            h.assertTrue(part.lying(), "not landed yet");
            h.assertTrue(part.shouldBeSaved(), "a lying wreck is not kept with its chunk");
            h.assertTrue(part.saveAsPassenger(new CompoundTag()), "a lying wreck is not written to its chunk (entity type noSave)");
        });
    }

    /**
     * The area cap must not let kept wrecks silence later blasts: with 64 kept parts lying within ~8 m, a Tomahawk hitting the same spot
     * still throws its clods and a Shahed shot down low over it still falls as its two parts.
     */
    @GameTest(template = "range", timeoutTicks = 200, batch = "wreck_cap", skyAccess = true)
    public static void keptWrecksDoNotSilenceLaterBlasts(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos spot = h.absolutePos(new BlockPos(16, 15, 16));
        level.setBlock(spot, Blocks.DIRT.defaultBlockState(), 2);
        List<DebrisEntity> kept = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            DebrisEntity p = DebrisEntity.wreck(level, spot.offset(i % 8 - 4, 2, i / 8 - 4).getCenter(), WreckPart.DRONE_PROP, 0,
                    new Vec3(0, -0.2, 0)).under(StrikeRules.ALL, null);
            level.addFreshEntity(p);
            kept.add(p);
        }
        StrikeGameTests.afterTest(h, () -> level.getEntitiesOfClass(DebrisEntity.class, h.getBounds().inflate(64)).forEach(e -> e.discard()));
        h.succeedWhen(() -> {
            h.assertTrue(kept.stream().allMatch(DebrisEntity::lying), "wrecks still falling");
            int tomahawk = DebrisSpawner.blast(level, WeaponType.MISSILE, spot.getCenter(), GroundMaterial.DIRT, false, StrikeRules.ALL, null);
            int shotDown = DebrisSpawner.wreck(level, WeaponType.DRONE, false, false, spot.above(20).getCenter(), new Vec3(1, 0, 0),
                    StrikeRules.ALL, null);
            h.assertTrue(tomahawk >= 2, "Tomahawk beside 64 kept wrecks threw " + tomahawk + " debris (2 clods expected)");
            h.assertTrue(shotDown == 2, "Shahed shot down over 64 kept wrecks fell as " + shotDown + " parts (2 expected)");
        });
    }
}
