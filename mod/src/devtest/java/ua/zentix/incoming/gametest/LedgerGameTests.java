package ua.zentix.incoming.gametest;

import com.github.quiltservertools.ledger.Ledger;
import com.github.quiltservertools.ledger.actions.ActionType;
import com.github.quiltservertools.ledger.actionutils.ActionSearchParams;
import com.github.quiltservertools.ledger.utility.Negatable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.GuestBlocksGameTests.Way;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.strike.RoundRef;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.Warheads;
import ua.zentix.world.WorldLaws;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * A strike beside Neo-Ledger itself: what it brings down stands again after a rollback. Only with the mod, which needs a newer NeoForge than we build on:
 * {@code ./gradlew runGameTestServer -Pneo_version=21.1.269 -PgametestBeside=ledger,kotlinforforge '-PgametestOnly=ledger_.*'}.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LedgerGameTests {
    private LedgerGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        if (!ModList.get().isLoaded("ledger")) return List.of();
        List<TestFunction> out = new ArrayList<>();
        out.add(test("tower", null));
        // the same tower by each way a burst takes what is built; through the engine with -Pengine
        out.add(test("new", Way.NEW));
        if (WorldLaws.ON) out.add(test("core", Way.CORE));
        return out;
    }

    private static TestFunction test(String name, @Nullable Way way) {
        return new TestFunction("ledger_" + name, "ledger." + name, "incoming:range", Rotation.NONE, 20000, 0, true, true, 1, 1, true, h -> Beside.tower(h, way));
    }

    /** Loaded only once the mod is found: it names its classes. */
    private static final class Beside {
        private static final int WIDE = 11, HIGH = 24;
        private static final BlockPos FOOT = new BlockPos(26, 11, 26);

        /** A missile at the foot of a tower: every block of it that went or came is in the log, under its owner's name, and a rollback puts all of them back, the chests with their things. */
        static void tower(GameTestHelper h, @Nullable Way way) {
            if (way == null) StrikeGameTests.gameSpeed(h);
            else GuestBlocksGameTests.way(h, way);
            ServerLevel level = h.getLevel();
            for (int y = 0; y < HIGH; y++) for (int x = 0; x < WIDE; x++) for (int z = 0; z < WIDE; z++) {
                boolean side = x == 0 || z == 0 || x == WIDE - 1 || z == WIDE - 1;
                if (side || y % 4 == 3) h.setBlock(FOOT.offset(x, y, z), side ? Blocks.BRICKS : Blocks.GRAY_CONCRETE);
            }
            BlockPos chest = FOOT.offset(5, 8, 5);
            h.setBlock(chest, Blocks.CHEST);
            ((ChestBlockEntity) level.getBlockEntity(h.absolutePos(chest))).setItem(0, new ItemStack(Items.DIAMOND, 5));
            BlockPos unopened = FOOT.offset(6, 12, 5);
            h.setBlock(unopened, Blocks.CHEST);
            ((ChestBlockEntity) level.getBlockEntity(h.absolutePos(unopened))).setLootTable(BuiltInLootTables.SIMPLE_DUNGEON, 7);
            BlockPos door = FOOT.offset(7, 8, 5);
            h.setBlock(door, Blocks.OAK_DOOR);
            h.setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            // what hangs on a wall or lies on a floor, and goes with it
            h.setBlock(FOOT.offset(4, 9, 1), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH));
            h.setBlock(FOOT.offset(3, 9, 1), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
            h.setBlock(FOOT.offset(3, 8, 5), Blocks.RED_CARPET);
            Map<BlockPos, BlockState> was = RuleGameTests.snapshot(h);

            UUID owner = OwnerGameTests.elsewhere(h, UUID.randomUUID(), "owner_ledger").getUUID();
            BlockPos inside = h.absolutePos(FOOT.offset(5, 1, 5));
            if (way != null) way.off(level, inside, 400, owner);
            else {
                Entity body = ModEntities.CRUISE_MISSILE.get().create(level);
                body.setDeltaMovement(0, -1, 0);
                Warheads.detonate(level, WeaponType.MISSILE, Vec3.atBottomCenterOf(h.absolutePos(FOOT.offset(-1, 1, 5))), body, owner, RoundRef.of(UUID.randomUUID(), 0, "ledger"));
            }

            BoundingBox box = BoundingBox.fromCorners(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(63, 39, 63)));
            ActionSearchParams ours = new ActionSearchParams(box, null, null, false, null, null, null, new HashSet<>(Set.of(Negatable.allow(owner))), null);
            long start = level.getGameTime();
            CompletableFuture<?>[] asked = new CompletableFuture<?>[1];
            h.startSequence().thenWaitUntil(() -> {
                        if (way == null || !way.goes(level, inside)) return;
                        StrikeGameTests.pause();
                        h.fail("still going on");
                    }).thenWaitUntil(() -> h.assertTrue(level.getGameTime() > start + 40 && StrikeWorld.get(level).idle() && !Destruction.falls(level, h.absolutePos(FOOT), 60), "still falling"))
                    // the log writes its queue every half second
                    .thenIdle(60).thenExecute(() -> asked[0] = Ledger.getApi().rollbackActions(ours))
                    .thenWaitUntil(() -> h.assertTrue(asked[0].isDone(), "the log is still being read")).thenExecute(() -> {
                        int gone = 0;
                        for (BlockPos p : in()) if (!h.getBlockState(p).equals(was.get(p))) gone++;
                        @SuppressWarnings("unchecked") List<ActionType> records = (List<ActionType>) asked[0].join();
                        h.assertTrue(gone > 500, "the tower stands: only " + gone + " blocks changed");
                        for (ActionType a : records) a.rollback(level.getServer());
                        int left = 0;
                        String first = "";
                        for (BlockPos p : in()) if (!h.getBlockState(p).equals(was.get(p)) && left++ < 5) first += (first.isEmpty() ? "" : ", ") + p.toShortString() + " " + was.get(p) + " -> " + h.getBlockState(p);
                        h.assertTrue(records.stream().anyMatch(a -> a.getSourceName().equals("cruise_missile")), "no record names the weapon");
                        Incoming.LOG.info("LEDGER {}: {} blocks of the tower changed, {} records, {} not put back", way == null ? "missile" : way, gone, records.size(), left);
                        h.assertTrue(left == 0, left + " of " + gone + " blocks are not put back by " + records.size() + " records: " + first);
                        h.assertTrue(level.getBlockEntity(h.absolutePos(chest)) instanceof ChestBlockEntity c && c.countItem(Items.DIAMOND) == 5, "the chest is back without its things");
                        h.assertTrue(level.getBlockEntity(h.absolutePos(unopened)) instanceof ChestBlockEntity c && BuiltInLootTables.SIMPLE_DUNGEON.equals(c.getLootTable()), "the chest nobody has opened is back without its loot");
                    }).thenSucceed();
        }

        private static Iterable<BlockPos> in() {
            return BlockPos.betweenClosed(FOOT, FOOT.offset(WIDE - 1, HIGH - 1, WIDE - 1));
        }
    }
}
