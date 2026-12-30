package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;
import org.joml.Vector3dc;
import ua.zentix.base.api.Craft;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.entity.DebrisEntity;
import ua.zentix.incoming.entity.WreckPart;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.DebrisSpawner;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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
     * One law for removal: a blast never clears a kept part, whether its owner is online or not; a player's hand does, unless a claim
     * mod cancels that player's hit ({@code AttackEntityEvent}, as Open Parties and Claims and FTB Chunks do to strangers). A claim that
     * only forbids explosions keeps nobody's hand off (review #855 round 2; FTB Chunks refuses an explosion of the claim's own player too).
     */
    @GameTest(template = "range", timeoutTicks = 100, batch = "wreck_remove", skyAccess = true, manualOnly = true)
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
            h.assertFalse(open.hurt(level.damageSources().explosion(player, player), 100), "a blast whose source is the player cleared the wreck");
            h.assertFalse(open.isRemoved(), "the wreck is gone after blasts");
            var claims = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            claims.add(net.minecraft.world.level.ChunkPos.asLong(claimed.blockPosition().getX() >> 4, claimed.blockPosition().getZ() >> 4));
            ClaimGameTests.Handler.install(h, claims);
            java.util.function.Consumer<net.neoforged.neoforge.event.entity.player.AttackEntityEvent> refuse = e -> {
                if (e.getEntity() == player && e.getTarget() == claimed) e.setCanceled(true);
            };
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(refuse);
            try {
                player.attack(claimed);
            } finally {
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(refuse);
            }
            h.assertFalse(claimed.isRemoved(), "a player whose hit the claim cancels cleared the wreck");
            player.attack(claimed);
            h.assertTrue(claimed.isRemoved(), "a claim that forbids explosions kept a player's hand off the wreck");
            player.attack(open);
            h.assertTrue(open.isRemoved(), "the wreck stays after a player's hit");
        });
    }

    /**
     * The area cap must not let kept wrecks silence later blasts: with 64 kept parts lying within ~8 m, a Tomahawk hitting the same spot
     * still throws its clods and a Shahed shot down low over it still falls as its two parts.
     */
    @GameTest(template = "range", timeoutTicks = 200, batch = "wreck_cap", skyAccess = true, manualOnly = true)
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
            int tomahawk = DebrisSpawner.blast(level, WeaponType.MISSILE, spot.getCenter(), GroundMaterial.DIRT, false, StrikeRules.ALL, null, null);
            int shotDown = DebrisSpawner.wreck(level, WeaponType.DRONE, false, false, spot.above(20).getCenter(), new Vec3(1, 0, 0),
                    StrikeRules.ALL, null);
            h.assertTrue(tomahawk >= 2, "Tomahawk beside 64 kept wrecks threw " + tomahawk + " debris (2 clods expected)");
            h.assertTrue(shotDown == 2, "Shahed shot down over 64 kept wrecks fell as " + shotDown + " parts (2 expected)");
        });
    }

    /**
     * A wreck at rest sleeps (no gravity or collision pass) and still falls the moment its support goes: one on a dirt block, one
     * on a fence post (its collision reaches 1.5 blocks up, so the wreck rests above the layer the post stands in) and one
     * centred on a block corner, held only by the block under its far quarter (the last of its 2 × 2 watched columns, as
     * raid wrecks straddle block edges). All fall within two ticks of their support breaking. The support breaks right after a
     * tick three into the wreck's recheck period, so the fall comes from the support watch, not from the periodic full pass
     * (report cpu-raid-3150, finding 7).
     */
    @GameTest(template = "range", timeoutTicks = 200, batch = "wreck_rest", skyAccess = true, manualOnly = true)
    public static void restingWreckFallsWhenItsSupportBreaks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos[] supports = {h.absolutePos(new BlockPos(10, 15, 16)), h.absolutePos(new BlockPos(16, 15, 16)), h.absolutePos(new BlockPos(22, 15, 16))};
        for (BlockPos p : supports) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = -6; dy <= 4; dy++) level.setBlock(p.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        level.setBlock(supports[0], Blocks.DIRT.defaultBlockState(), 2);
        level.setBlock(supports[1], Blocks.OAK_FENCE.defaultBlockState(), 2);
        level.setBlock(supports[2], Blocks.DIRT.defaultBlockState(), 2);
        String[] names = {"dirt", "fence", "corner"};
        Vec3[] at = {supports[0].above(3).getCenter(), supports[1].above(3).getCenter(),
                Vec3.atLowerCornerOf(supports[2].above(3))};
        int n = supports.length;
        DebrisEntity[] wrecks = new DebrisEntity[n];
        for (int i = 0; i < n; i++) {
            wrecks[i] = DebrisEntity.wreck(level, at[i], WreckPart.DRONE_PROP, 0, new Vec3(0, -0.2, 0)).under(StrikeRules.ALL, null);
            level.addFreshEntity(wrecks[i]);
        }
        StrikeGameTests.afterTest(h, () -> {
            for (DebrisEntity w : wrecks) w.discard();
        });
        double[] restY = new double[n];
        int[] brokeAt = new int[n];
        java.util.Arrays.fill(brokeAt, -1);
        boolean[] fell = new boolean[n];
        h.onEachTick(() -> {
            for (int i = 0; i < n; i++) {
                DebrisEntity w = wrecks[i];
                if (brokeAt[i] < 0) {
                    if (!w.lying() || (w.tickCount + w.getId()) % DebrisEntity.REST_RECHECK != 3 || w.tickCount < 40) continue;
                    h.assertTrue(w.resting(), names[i] + " wreck lying still is not asleep");
                    if (i == 1) h.assertTrue(w.getY() > supports[1].getY() + 1.4, "the wreck does not rest on the fence post");
                    if (i == 2) h.assertTrue(Math.abs(w.getX() - supports[2].getX()) < 0.05 && Math.abs(w.getZ() - supports[2].getZ()) < 0.05,
                            "the corner wreck is not centred on its support's corner: " + w.position());
                    restY[i] = w.getY();
                    brokeAt[i] = w.tickCount;
                    level.setBlock(supports[i], Blocks.AIR.defaultBlockState(), 3);
                } else if (!fell[i] && w.tickCount >= brokeAt[i] + 2) {
                    h.assertTrue(w.getY() < restY[i] - 0.01, names[i] + " wreck still hangs " + (w.getY() - restY[i]) + " two ticks after its support broke");
                    fell[i] = true;
                }
            }
            for (boolean f : fell) if (!f) return;
            h.succeed();
        });
    }

    /**
     * A craft arriving at a sleeping wreck wakes it: Sable pushes an entity only inside its own move, so a wreck asleep while a
     * craft's bounds come within {@link DebrisEntity#REST_CRAFT_REACH} would let the hull pass through it (review of #891, serious 1). A
     * 3 × 3 plank craft, held by teleport 1 block above the wreck's top, crosses over it at 1 block/tick along −Z: on every
     * tick its bounds stayed within reach before and after the wreck's tick, the wreck is awake. Without Sable: nothing to
     * check.
     */
    @GameTest(template = "runway", timeoutTicks = 400, batch = "wreck_rest_craft", skyAccess = true, manualOnly = true)
    public static void craftArrivingWakesSleepingWreck(GameTestHelper h) {
        if (!ModList.get().isLoaded("sable")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        // runway ground y 0–2: the wreck lies on its top at y 3
        BlockPos rest = new BlockPos(16, 3, 40);
        BlockPos deckFrom = rest.offset(-1, 2, 12), deckTo = rest.offset(1, 2, 14);
        BlockPos.betweenClosed(rest.offset(-2, 0, -8), rest.offset(2, 4, 16)).forEach(p -> h.setBlock(p, Blocks.AIR));
        BlockPos.betweenClosed(deckFrom, deckTo).forEach(p -> h.setBlock(p, Blocks.OAK_PLANKS));
        DebrisEntity wreck = DebrisEntity.wreck(level, Vec3.atBottomCenterOf(h.absolutePos(rest)).add(0, 1, 0), WreckPart.DRONE_PROP, 0,
                new Vec3(0, -0.2, 0)).under(StrikeRules.ALL, null);
        level.addFreshEntity(wreck);
        SubLevelAccess[] craft = new SubLevelAccess[1];
        Vec3[] hold = new Vec3[1];
        StrikeGameTests.afterTest(h, () -> {
            wreck.discard();
            if (craft[0] != null) CraftLauncherGameTests.Physics.remove(level, craft[0]);
        });
        boolean[] crossing = new boolean[1], nearBefore = new boolean[1];
        int[] nearTicks = new int[1];
        h.onEachTick(() -> {
            if (craft[0] == null || hold[0] == null) return;
            boolean near = Craft.mayHaveCraftNear(level, wreck.position(), DebrisEntity.REST_CRAFT_REACH);
            if (crossing[0]) {
                // near both before and after the wreck's tick of this server tick: the pose it saw was near
                if (near && nearBefore[0]) {
                    nearTicks[0]++;
                    h.assertFalse(wreck.resting(), "wreck asleep with a craft " + craftDistance(craft[0], wreck) + " blocks away");
                }
                hold[0] = hold[0].add(0, 0, -1);
            }
            nearBefore[0] = near;
            CraftLauncherGameTests.Physics.teleport(level, craft[0], hold[0], new Quaterniond());
        });
        BlockPos a = h.absolutePos(deckFrom), b = h.absolutePos(deckTo);
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(wreck.resting(), "wreck not asleep yet"))
                .thenExecute(() -> command(level, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                        Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), b.getY(),
                        Math.max(a.getZ(), b.getZ()))))
                .thenWaitUntil(() -> {
                    List<SubLevelAccess> near = Craft.near(level, Vec3.atCenterOf(h.absolutePos(rest.offset(0, 2, 13))), 8);
                    h.assertFalse(near.isEmpty(), "craft not assembled");
                    craft[0] = near.getFirst();
                    Vector3dc p = craft[0].logicalPose().position();
                    hold[0] = new Vec3(p.x(), p.y(), p.z());
                })
                .thenWaitUntil(() -> h.assertTrue(wreck.resting(), "wreck not asleep with the craft 12 blocks away"))
                .thenExecute(() -> crossing[0] = true)
                .thenWaitUntil(() -> h.assertTrue(hold[0].z < wreck.getZ() - 8, "craft still crossing at z " + hold[0].z))
                .thenExecute(() -> h.assertTrue(nearTicks[0] >= 6, "craft was near the wreck on only " + nearTicks[0] + " ticks"))
                .thenSucceed();
    }

    private static String craftDistance(SubLevelAccess craft, DebrisEntity wreck) {
        Vector3dc p = craft.logicalPose().position();
        return String.format(Locale.ROOT, "%.1f", new Vec3(p.x(), p.y(), p.z()).distanceTo(wreck.position()));
    }

    private static void command(ServerLevel level, String command) {
        MinecraftServer server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withSuppressedOutput(), command);
    }
}
