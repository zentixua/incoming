package ua.zentix.incoming.gametest;

import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.Craft;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.registry.ModDamageTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

/** Incoming beside the mods of the world's explosions and fires ({@code -PworldMods}); without them the tests that need them pass empty. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorldModsGameTests {
    private static final ResourceLocation KEPT = ResourceLocation.fromNamespaceAndPath("zentix_explosions", "keeps_its_explosion");
    private static final BlockPos AT = new BlockPos(16, 3, 40);

    private WorldModsGameTests() {}

    /** A strike's own explosions are Incoming's: a round that is not on the list would go off twice as strong by the world's laws. */
    @GameTest(template = "pad", batch = "world_mods_list", manualOnly = true)
    public static void everyRoundKeepsItsExplosion(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TagKey<EntityType<?>> kept = TagKey.create(Registries.ENTITY_TYPE, KEPT);
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (!BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals(Incoming.MOD_ID)) continue;
            if (type.create(level) instanceof StrikeProjectile) h.assertTrue(type.is(kept), type + " is not on the list");
        }
        var damage = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        for (var type : List.of(ModDamageTypes.STRIKE, ModDamageTypes.NUCLEAR_BLAST, ModDamageTypes.PLAYER_NUCLEAR_BLAST)) {
            h.assertTrue(damage.getHolderOrThrow(type).is(TagKey.create(Registries.DAMAGE_TYPE, KEPT)), type + " is not on the list");
        }
        h.succeed();
    }

    /** An explosion whose author lights, in a wooden house: the game's fire it leaves on the floor becomes ours. */
    @GameTest(template = "runway", batch = "world_mods_house", timeoutTicks = 4000, skyAccess = true, manualOnly = true)
    public static void aBlastSetsAWoodenHouseOnFire(GameTestHelper h) {
        if (!ModList.get().isLoaded("zentix_explosions") || !ModList.get().isLoaded("zentix_fires")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        GameRules.BooleanValue tick = level.getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        boolean ticked = tick.get();
        tick.set(true, level.getServer());
        BlockPos from = h.absolutePos(AT.offset(-4, -1, -4)), to = h.absolutePos(AT.offset(4, 5, 4));
        StrikeGameTests.afterTest(h, () -> {
            for (BlockPos p : BlockPos.betweenClosed(from, to)) Fires.douse(level, p.immutable(), 1, 100);
            tick.set(ticked, level.getServer());
        });
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) for (int y = -1; y <= 5; y++) {
            boolean shell = Math.max(Math.abs(x), Math.abs(z)) == 4 || y == 5 || y == -1;
            h.setBlock(AT.offset(x, y, z), shell ? Blocks.OAK_PLANKS : Blocks.AIR);
        }
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(AT));
        h.runAfterDelay(20, () -> level.explode(null, c.x, c.y + .1, c.z, 3, true, Level.ExplosionInteraction.BLOCK));
        h.succeedWhen(() -> {
            int burns = 0;
            for (BlockPos p : BlockPos.betweenClosed(from, to)) if (Fires.burns(level, p)) burns++;
            h.assertTrue(burns > 0, "nothing burns by our law");
        });
    }

    /** TNT beside an assembled craft: it breaks, by the game's law or by ours. */
    @GameTest(template = "runway", batch = "world_mods_craft", timeoutTicks = 4000, skyAccess = true, manualOnly = true)
    public static void tntBreaksACraft(GameTestHelper h) {
        craft(h, (level, craft) -> {
            Vec3 at = Craft.center(craft).add(0, 1, 0);
            PrimedTnt tnt = new PrimedTnt(level, at.x, at.y, at.z, null);
            tnt.setDeltaMovement(Vec3.ZERO);
            tnt.setFuse(10);
            level.addFreshEntity(tnt);
        });
    }

    /** Fire on a craft stays the game's, which burns it. */
    @GameTest(template = "runway", batch = "world_mods_craft_fire", timeoutTicks = 40000, skyAccess = true, manualOnly = true)
    public static void fireBurnsACraft(GameTestHelper h) {
        GameRules.BooleanValue tick = h.getLevel().getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        boolean ticked = tick.get();
        tick.set(true, h.getLevel().getServer());
        StrikeGameTests.afterTest(h, () -> tick.set(ticked, h.getLevel().getServer()));
        craft(h, (level, craft) -> {
            List<BlockPos> deck = new ArrayList<>();
            for (BlockPos p : Craft.plotCells(craft)) if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) deck.add(p.above());
            for (BlockPos p : deck) level.setBlockAndUpdate(p, Blocks.FIRE.defaultBlockState());
        });
    }

    private static void craft(GameTestHelper h, BiConsumer<ServerLevel, SubLevelAccess> harm) {
        if (!ModList.get().isLoaded("sable")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) h.setBlock(AT.offset(x, 0, z), Blocks.OAK_PLANKS);
        Vec3 site = Vec3.atCenterOf(h.absolutePos(AT));
        StrikeGameTests.afterTest(h, () -> {
            for (SubLevelAccess s : Craft.near(level, site, 32)) CraftLauncherGameTests.Physics.remove(level, s);
        });
        SubLevelAccess[] craft = new SubLevelAccess[1];
        int[] whole = new int[1];
        h.startSequence().thenExecute(() -> {
            BlockPos a = h.absolutePos(AT.offset(-3, 0, -3)), b = h.absolutePos(AT.offset(3, 0, 3));
            CraftLauncherGameTests.command(level, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d", Math.min(a.getX(), b.getX()), a.getY(),
                    Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), b.getY(), Math.max(a.getZ(), b.getZ())), true);
        }).thenWaitUntil(() -> {
            List<SubLevelAccess> near = Craft.near(level, site, 8);
            h.assertFalse(near.isEmpty(), "craft not assembled");
            craft[0] = near.getFirst();
        }).thenIdle(20).thenExecute(() -> {
            whole[0] = planks(level, craft[0]);
            h.assertTrue(whole[0] == 49, whole[0] + " planks of 49 in the craft");
            harm.accept(level, craft[0]);
        }).thenWaitUntil(() -> {
            int left = planks(level, craft[0]);
            h.assertTrue(left < whole[0], "the craft is whole");
        }).thenSucceed();
    }

    private static int planks(ServerLevel level, SubLevelAccess craft) {
        int n = 0;
        for (BlockPos p : Craft.plotCells(craft)) if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) n++;
        return n;
    }
}
