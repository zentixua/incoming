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
     * One law for removal: a blast never clears a kept part, whether its owner is online or not; a player's hand does, except inside a
     * claim that refuses that player (review #855 round 2).
     */
    @GameTest(template = "range", timeoutTicks = 100, batch = "wreck_remove", skyAccess = true)
    public static void onlyAPlayersHandClearsAWreckOutsideClaims(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos floor = h.absolutePos(new BlockPos(8, 15, 16));
        // 32 blocks east: always another chunk, the claimed one
        BlockPos floor2 = h.absolutePos(new BlockPos(40, 15, 16));
        level.setBlock(floor, Blocks.DIRT.defaultBlockState(), 2);
        level.setBlock(floor2, Blocks.DIRT.defaultBlockState(), 2);
        DebrisEntity open = DebrisEntity.wreck(level, floor.above(2).getCenter(), WreckPart.DRONE_PROP, 0, new Vec3(0, -0.2, 0)).under(StrikeRules.ALL, null);
        DebrisEntity claimed = DebrisEntity.wreck(level, floor2.above(2).getCenter(), WreckPart.DRONE_PROP, 0, new Vec3(0, -0.2, 0)).under(StrikeRules.ALL, null);
        level.addFreshEntity(open);
        level.addFreshEntity(claimed);
        StrikeGameTests.afterTest(h, () -> {
            open.discard();
            claimed.discard();
        });
        var player = new net.neoforged.neoforge.common.util.FakePlayer(level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "wrecker"));
        h.succeedWhen(() -> {
            h.assertTrue(open.lying() && claimed.lying(), "wrecks still falling");
            // a strike blast naming an online owner as attacker, and the same blast with no attacker
            h.assertFalse(open.hurt(level.damageSources().explosion(null, player), 100), "a blast credited to an online player cleared the wreck");
            h.assertFalse(open.hurt(level.damageSources().explosion(null, null), 100), "a blast cleared the wreck");
            h.assertFalse(open.isRemoved(), "the wreck is gone after blasts");
            var claims = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            claims.add(net.minecraft.world.level.ChunkPos.asLong(claimed.blockPosition().getX() >> 4, claimed.blockPosition().getZ() >> 4));
            ClaimGameTests.Handler.install(h, claims);
            h.assertFalse(claimed.hurt(level.damageSources().playerAttack(player), 1), "a player cleared a wreck in a claim that refuses them");
            h.assertFalse(claimed.isRemoved(), "the claimed wreck is gone");
            h.assertTrue(open.hurt(level.damageSources().playerAttack(player), 1), "a player's hand did not clear the wreck");
            h.assertTrue(open.isRemoved(), "the wreck stays after a player's hit");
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
