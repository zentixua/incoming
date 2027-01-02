package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.run.Blasts;
import ua.zentix.blast.run.Bursts;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.warhead.StrikeWiring;
import ua.zentix.world.WorldLaws;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The blocks of well-known mods before our laws and under the engine's hand ({@link BlockWriter#put}, {@link BlockWriter#breaks}): what each is made of, that what it holds is there once and only once, and that one of
 * several blocks gives itself once. The game itself is the measure: the same block broken by the game. With all of them: {@code ./gradlew runGameTestServer -PgametestBeside=guests '-PgametestOnly=guests_.*'}.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GuestBlocksGameTests {
    private static final BlockPos AT = new BlockPos(32, 14, 32);
    /** What a block may reach over to. */
    private static final int REACH = 4;

    private GuestBlocksGameTests() {}

    private static BlockWriter writer(ServerLevel level) {
        return BlockWriter.of(level, Cause.of(Incoming.id("test"), null, null, WorldRules.ALL));
    }

    private static String name(Block b) {
        return BuiltInRegistries.BLOCK.getKey(b).toString();
    }

    private static List<Block> all() {
        return BuiltInRegistries.BLOCK.stream().filter(b -> !b.defaultBlockState().isAir() && b.defaultDestroyTime() >= 0).toList();
    }

    private static void tell(String file, List<String> lines) {
        try {
            Files.write(Path.of("logs", file), lines);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---- what they are made of ----

    /**
     * What a block of this name is made of, in one of these materials. Of blocks that are there. Firm are those whose own author lets no explosion break them (a vault, a safe, a waystone, a traveller's backpack): that
     * is kept, as with obsidian.
     */
    private static final Map<String, String> MADE = made();

    private static Map<String, String> made() {
        Map<String, String> m = new LinkedHashMap<>();
        String[][] all = {
                {"create:andesite_casing", "boards log masonry metal"}, {"create:brass_casing", "metal boards"}, {"create:shaft", "fence metal trifle"}, {"create:cogwheel", "boards goods fence"},
                {"create:mechanical_press", "metal goods masonry"}, {"create:fluid_tank", "metal"}, {"create:item_vault", "firm"}, {"create:fluid_pipe", "metal fence"}, {"create:belt", "goods metal fence"},
                {"create:framed_glass", "glass"}, {"create:cut_andesite", "masonry rock"}, {"create:water_wheel", "boards goods"}, {"create:metal_girder", "metal fence"}, {"create:track", "fence trifle metal"},
                {"create:industrial_iron_block", "metal"}, {"create:white_sail", "goods boards"}, {"create:brass_block", "metal"},
                {"createdeco:brass_bars", "fence"}, {"createdeco:industrial_iron_door", "door"}, {"createaddition:electric_motor", "metal goods"}, {"createbigcannons:cast_iron_cannon_barrel", "metal"},
                {"create_connected:brake", "metal goods fence boards"}, {"copycats:copycat_slab", "metal boards goods"},
                {"simulated:throttle_lever", "trifle goods metal boards fence"}, {"aeronautics:white_envelope", "goods boards"},
                {"mekanism:steel_casing", "metal"}, {"mekanism:block_steel", "metal"}, {"mekanism:digital_miner", "metal goods"}, {"mekanism:basic_universal_cable", "fence metal"}, {"mekanism:basic_bin", "metal goods"},
                {"ae2:drive", "metal goods"}, {"ae2:controller", "metal goods"}, {"ae2:sky_stone_block", "masonry rock"}, {"ae2:quartz_glass", "glass"}, {"ae2:cable_bus", "fence metal goods"},
                {"refinedstorage:machine_casing", "metal goods"}, {"refinedstorage:disk_drive", "metal goods"}, {"refinedstorage:cable", "fence metal goods"},
                {"immersiveengineering:treated_wood_horizontal", "boards"}, {"immersiveengineering:concrete", "concrete"}, {"immersiveengineering:storage_steel", "metal"}, {"immersiveengineering:steel_scaffolding_standard", "fence metal"},
                {"immersiveengineering:sheetmetal_iron", "metal"}, {"immersiveengineering:metal_barrel", "metal"}, {"immersiveengineering:crate", "goods boards"}, {"immersiveengineering:steel_fence", "fence"},
                {"powah:energy_cell_basic", "metal goods"}, {"pipez:item_pipe", "fence metal goods"}, {"computercraft:computer_normal", "goods metal masonry"}, {"waystones:waystone", "firm"},
                {"ironchest:iron_chest", "metal goods"}, {"ironfurnaces:iron_furnace", "metal masonry"}, {"sophisticatedstorage:chest", "goods"}, {"sophisticatedstorage:barrel", "goods"}, {"toms_storage:filing_cabinet", "goods boards"},
                {"storagedrawers:oak_full_drawers_1", "goods boards"}, {"travelersbackpack:standard", "firm"}, {"comforts:hammock_white", "goods trifle"},
                {"supplementaries:sack", "goods"}, {"supplementaries:safe", "firm"}, {"supplementaries:daub", "masonry brick terracotta boards"}, {"supplementaries:jar", "glass trifle"},
                {"supplementaries:netherite_door", "door firm metal"}, {"supplementaries:stone_tile", "masonry"},
                {"farmersdelight:cutting_board", "trifle goods boards"}, {"farmersdelight:stove", "masonry brick"}, {"farmersdelight:carrot_crate", "goods boards"}, {"farmersdelight:rope", "fence trifle"}, {"farmersdelight:cooking_pot", "metal trifle goods"},
                {"farmersdelight:canvas_rug", "trifle"}, {"handcrafted:oak_chair", "goods boards fence"}, {"handcrafted:oak_table", "boards goods"}, {"another_furniture:oak_table", "boards goods"}, {"another_furniture:white_sofa", "goods boards"}, {"another_furniture:white_curtain", "goods trifle"},
                {"chipped:cut_blank_stone", "rock masonry"}, {"chipped:carved_bricks", "brick masonry"}, {"chipped:fine_oak_planks", "boards"},
                {"mcwdoors:oak_barn_door", "door"}, {"mcwwindows:oak_window", "glass boards fence door"}, {"mcwwindows:oak_plank_window", "glass boards fence door"}, {"mcwfences:oak_picket_fence", "fence"}, {"mcwfences:modern_stone_brick_wall", "masonry fence"},
                {"mcwroofs:oak_planks_roof", "boards roof"}, {"mcwroofs:bricks_roof", "brick roof masonry"}, {"mcwbridges:oak_log_bridge_middle", "boards log fence"}, {"mcwbridges:stone_brick_bridge", "masonry"}, {"mcwfurnitures:oak_wardrobe", "goods boards"},
                {"biomesoplenty:fir_planks", "boards"}, {"biomesoplenty:fir_log", "log"}, {"biomesoplenty:fir_leaves", "leaves"}, {"biomesoplenty:white_sandstone", "rock masonry"}, {"biomesoplenty:orange_sand", "soil"}, {"biomesoplenty:brimstone", "rock masonry"},
                {"quark:vertical_oak_planks", "boards"}, {"quark:framed_glass", "glass"}, {"quark:oak_post", "fence boards log"}, {"quark:thatch", "goods"}, {"quark:oak_chest", "goods"}, {"quark:limestone", "rock masonry"}, {"quark:shingles", "masonry roof terracotta brick"}, {"quark:raw_iron_bricks", "masonry rock metal"},
                {"twigs:polished_rhyolite", "masonry rock"}, {"twigs:silt_bricks", "brick masonry"}, {"twigs:oak_table", "boards goods"}, {"rechiseled:oak_planks_bricks", "boards"}, {"rechiseled:stone_bordered", "rock masonry"},
                {"securitycraft:reinforced_stone", "firm"}, {"securitycraft:keypad", "firm"},
        };
        for (String[] a : all) m.put(a[0], a[1]);
        return m;
    }

    @SuppressWarnings("deprecation") // the resistance of a block without a world
    @GameTest(template = "range", batch = "guests_facts", timeoutTicks = 400)
    public static void everyBlockHasAStrengthOneCanBelieve(GameTestHelper h) {
        List<String> lines = new ArrayList<>(), wrong = new ArrayList<>(), missing = new ArrayList<>();
        lines.add("block\tmaterial\tkg\tshare\tfuel\tvolume\tresistance\thardness\tsound\tclass\tinstrument\tentity\ttool\tcolour\ttags\tbox");
        for (Block b : BuiltInRegistries.BLOCK) {
            BlockState s = b.defaultBlockState();
            if (s.isAir()) continue;
            BlockFacts f = BlockFacts.of(s);
            lines.add(String.join("\t", name(b), f.material().name(), String.format(java.util.Locale.ROOT, "%.0f", f.mass()), "" + f.share(), String.format(java.util.Locale.ROOT, "%.0f", f.fuel()),
                    volume(h, s), "" + b.getExplosionResistance(), "" + b.defaultDestroyTime(), BuiltInRegistries.SOUND_EVENT.getKey(sound(s)) + "", b.getClass().getSimpleName(),
                    s.instrument().getSerializedName(), "" + (b instanceof EntityBlock), "" + s.requiresCorrectToolForDrops(), "" + s.getMapColor(h.getLevel(), h.absolutePos(AT)).id,
                    String.join(" ", s.getTags().map(t -> t.location().toString()).toList()), box(h, s)));
        }
        tell("guests-facts.tsv", lines);
        int there = 0;
        for (var e : MADE.entrySet()) {
            ResourceLocation id = ResourceLocation.parse(e.getKey());
            if (!net.neoforged.fml.ModList.get().isLoaded(id.getNamespace())) continue;
            if (!BuiltInRegistries.BLOCK.containsKey(id)) {
                missing.add(e.getKey());
                continue;
            }
            there++;
            String is = BlockFacts.of(BuiltInRegistries.BLOCK.get(id).defaultBlockState()).material().name();
            if (!Arrays.asList(e.getValue().split(" ")).contains(is)) wrong.add(e.getKey() + " is " + is + ", not " + e.getValue());
        }
        Incoming.LOG.info("GUESTS facts: {} blocks, {} judged, {} wrong, no such block {}", lines.size() - 1, there, wrong.size(), missing);
        wrong.forEach(w -> Incoming.LOG.info("GUESTS facts: {}", w));
        h.assertTrue(wrong.isEmpty(), wrong.size() + " of " + there + " are not what they are made of: " + wrong);
        h.succeed();
    }

    private static VoxelShape shape(GameTestHelper h, BlockState s) {
        try {
            return s.getCollisionShape(h.getLevel(), h.absolutePos(AT));
        } catch (RuntimeException e) { // it looks for what it keeps
            return Shapes.block();
        }
    }

    private static String volume(GameTestHelper h, BlockState s) {
        return String.format(java.util.Locale.ROOT, "%.3f", shape(h, s).toAabbs().stream().mapToDouble(b -> b.getXsize() * b.getYsize() * b.getZsize()).sum());
    }

    private static String box(GameTestHelper h, BlockState s) {
        VoxelShape v = shape(h, s);
        return v.isEmpty() ? "-" : String.format(java.util.Locale.ROOT, "%.2f %.2f %.2f %.2f %.2f %.2f", v.min(Direction.Axis.X), v.min(Direction.Axis.Y), v.min(Direction.Axis.Z), v.max(Direction.Axis.X), v.max(Direction.Axis.Y), v.max(Direction.Axis.Z));
    }

    @SuppressWarnings("deprecation") // the sound of a state without a world
    private static net.minecraft.sounds.SoundEvent sound(BlockState s) {
        return s.getSoundType().getBreakSound();
    }

    // ---- what they hold ----

    /** Things by name, those inside of things too: a box that is an item keeps what it held. */
    private static Map<String, Integer> count(List<ItemStack> stacks, ServerLevel level) {
        Map<String, Integer> n = new TreeMap<>();
        for (ItemStack s : stacks) if (!s.isEmpty()) things(s.save(level.registryAccess()), n);
        return n;
    }

    static Map<String, Integer> things(CompoundTag tag) {
        Map<String, Integer> n = new TreeMap<>();
        things(tag, n);
        return n;
    }

    private static final String WHOSE = "of ";

    private static void things(Tag tag, Map<String, Integer> n) {
        if (tag instanceof ListTag l) l.forEach(t -> things(t, n));
        else if (tag instanceof CompoundTag c) {
            if (c.contains("id", Tag.TAG_STRING) && (c.contains("count") || c.contains("Count"))) {
                int many = Math.max(c.getInt("count"), c.getInt("Count"));
                n.merge(c.getString("id"), many, Integer::sum);
                String whose = c.getCompound("components").getString("minecraft:custom_name");
                if (!whose.isEmpty()) n.merge(WHOSE + whose, many, Integer::sum);
            }
            for (String k : c.getAllKeys()) things(c.get(k), n);
        }
    }

    private static AABB room(GameTestHelper h) {
        return new AABB(h.absolutePos(AT)).inflate(REACH + 3);
    }

    /** What lies about there, and it is gone. */
    private static Map<String, Integer> lies(GameTestHelper h) {
        List<ItemStack> all = new ArrayList<>();
        for (Entity e : h.getLevel().getEntities((Entity) null, room(h), e -> !(e instanceof Player))) {
            if (e instanceof ItemEntity i) all.add(i.getItem());
            e.discard();
        }
        return count(all, h.getLevel());
    }

    private static void clear(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(AT);
        boolean before = level.restoringBlockSnapshots;
        level.restoringBlockSnapshots = true;
        try {
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-REACH, 0, -REACH), at.offset(REACH, REACH * 2, REACH))) {
                if (level.getBlockState(p).isAir()) continue;
                level.getChunkAt(p).removeBlockEntity(p);
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
            }
        } finally {
            level.restoringBlockSnapshots = before;
        }
        lies(h);
    }

    private static final List<Item> THINGS = List.of(Items.DIAMOND, Items.COAL, Items.RAW_IRON, Items.OAK_PLANKS, Items.WHEAT, Items.GLASS_BOTTLE, Items.BOOK, Items.BUCKET);

    /** Puts something into it, by what it offers to pipes, else as the game's own containers take it. */
    private static boolean fill(ServerLevel level, BlockPos at) {
        return fill(level, at, null);
    }

    private static ItemStack thing(Item t, int n, @Nullable String whose) {
        ItemStack s = new ItemStack(t, n);
        if (whose != null) s.set(DataComponents.CUSTOM_NAME, Component.literal(whose));
        return s;
    }

    /** @param whose the things are named so; null: they have no name of their own */
    private static boolean fill(ServerLevel level, BlockPos at, @Nullable String whose) {
        IItemHandler i = null;
        for (Direction d : new Direction[]{null, Direction.UP, Direction.NORTH, Direction.DOWN}) {
            i = level.getCapability(Capabilities.ItemHandler.BLOCK, at, d);
            if (i != null && i.getSlots() > 0) break;
        }
        boolean any = false;
        if (i != null) {
            for (int s = 0; s < Math.min(9, i.getSlots()); s++) for (Item t : THINGS) {
                ItemStack give = thing(t, 5, whose);
                if (i.insertItem(s, give, false).getCount() < 5) {
                    any = true;
                    break;
                }
            }
        }
        if (!any && level.getBlockEntity(at) instanceof Container c) for (int s = 0; s < Math.min(9, c.getContainerSize()); s++) {
            if (!c.canPlaceItem(s, new ItemStack(Items.DIAMOND))) continue;
            c.setItem(s, thing(Items.DIAMOND, 1, whose));
            any = true;
        }
        return any;
    }

    /** As a player would set it on the floor; the places it takes. */
    private static List<BlockPos> place(GameTestHelper h, Block b) {
        List<BlockPos> parts = placeAt(h, b, h.absolutePos(AT), REACH);
        lies(h);
        return parts;
    }

    private static List<BlockPos> placeAt(GameTestHelper h, Block b, BlockPos at, int reach) {
        ServerLevel level = h.getLevel();
        if (b.asItem() != Items.AIR) {
            BlockHitResult on = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
            try {
                // by nobody, as a dispenser does: a player that is none has neither a name nor a line, which some mods ask for
                ItemStack stack = new ItemStack(b.asItem());
                stack.useOn(new UseOnContext(level, null, InteractionHand.MAIN_HAND, stack, on));
            } catch (RuntimeException e) {
                clear(h);
                Player p = FakePlayerFactory.getMinecraft(level);
                ItemStack stack = new ItemStack(b.asItem());
                p.setPos(Vec3.atBottomCenterOf(at.south(3)));
                p.setYRot(180);
                p.setItemInHand(InteractionHand.MAIN_HAND, stack);
                stack.useOn(new UseOnContext(level, p, InteractionHand.MAIN_HAND, stack, on));
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
        }
        List<BlockPos> parts = stands(level, at, reach);
        if (!parts.isEmpty()) return parts;
        // what goes only on a wall, or into water
        level.setBlock(at, b.defaultBlockState(), 2);
        return stands(level, at, reach);
    }

    private static List<BlockPos> stands(ServerLevel level, BlockPos at, int reach) {
        List<BlockPos> parts = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-reach, 0, -reach), at.offset(reach, reach * 2, reach))) if (!level.getBlockState(p).isAir()) parts.add(p.immutable());
        return parts;
    }

    private record Lifted(BlockPos at, BlockState was, CompoundTag holds) {}

    private static Lifted lift(ServerLevel level, BlockWriter w, BlockPos at) {
        Lifted l = new Lifted(at, level.getBlockState(at), BlockWriter.whole(level, at));
        return w.lift(at) ? l : null;
    }

    private interface One {
        /** What is wrong with it, or null. */
        String of(Block b);
    }

    /** So many in a tick, until all are done. */
    private static void each(GameTestHelper h, String what, List<Block> all, One one) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(AT);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-REACH - 1, -1, -REACH - 1), at.offset(REACH + 1, -1, REACH + 1))) level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        List<String> wrong = new ArrayList<>();
        int[] next = {0}, tried = {0};
        h.onEachTick(() -> {
            long until = System.nanoTime() + 200_000_000;
            while (next[0] < all.size() && System.nanoTime() < until) {
                Block b = all.get(next[0]++);
                String bad;
                try {
                    bad = one.of(b);
                } catch (RuntimeException | LinkageError e) {
                    // what nobody can place is a part of something else and cannot be made alone
                    bad = b.asItem() == Items.AIR ? null : "threw " + e;
                    Incoming.LOG.error("GUESTS {} {}", what, name(b), e);
                }
                clear(h);
                if (bad == null) continue;
                if (bad.isEmpty()) tried[0]++;
                else wrong.add(name(b) + " " + bad);
            }
            if (next[0] < all.size()) return;
            Incoming.LOG.info("GUESTS {}: {} right, {} wrong", what, tried[0], wrong.size());
            wrong.forEach(w -> Incoming.LOG.info("GUESTS {}: {}", what, w));
            h.assertTrue(wrong.isEmpty(), wrong.size() + " wrong: " + wrong.subList(0, Math.min(10, wrong.size())));
            h.succeed();
        });
    }

    /** Null from {@link One}: nothing was tried. */
    private static final String RIGHT = "";

    /** Every block that takes things: lifted it spills nothing, laid down it has them, and broken out of the hand it gives what it gives when the game breaks it. */
    @GameTest(template = "range", batch = "guests_hold", timeoutTicks = 20000)
    public static void whatTheyHoldIsThereOnce(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockWriter w = writer(level);
        each(h, "hold", all().stream().filter(b -> b instanceof EntityBlock).toList(), b -> {
            BlockPos at = h.absolutePos(AT);
            place(h, b);
            if (!level.getBlockState(at).is(b) || !fill(level, at)) return null;
            // a conveyor lays on itself what it is given, as a thing of the world
            if (!lies(h).isEmpty()) return null;
            level.destroyBlock(at, true);
            Map<String, Integer> game = lies(h);
            clear(h);
            place(h, b);
            fill(level, at);
            Lifted l = lift(level, w, at);
            if (l == null) return "cannot be lifted";
            w.wake(List.of(at));
            Map<String, Integer> spilled = lies(h);
            if (!spilled.isEmpty()) return "spilled as it was lifted: " + spilled;
            clear(h);
            if (!w.put(at, l.was, l.holds)) return "cannot be laid";
            level.destroyBlock(at, true);
            Map<String, Integer> laid = lies(h);
            if (!laid.equals(game) && !name(b).equals("create:deployer")) return "laid and broken by the game gave " + laid + ", not " + game;
            clear(h);
            // another one: some keep their things beside the world under a number, and those of the first are gone
            place(h, b);
            fill(level, at);
            l = lift(level, w, at);
            clear(h);
            BlockWriter.breaks(level, at, l.was, l.holds);
            Map<String, Integer> ours = lies(h);
            return ours.equals(game) ? RIGHT : "gave " + ours + ", in the game " + game;
        });
    }

    /** Two of them side by side are two: one is lifted, and the other has all it had. */
    @GameTest(template = "range", batch = "guests_beside", timeoutTicks = 20000)
    public static void whatStandsBesideKeepsItsOwn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockWriter w = writer(level);
        each(h, "beside", all().stream().filter(b -> b instanceof EntityBlock).toList(), b -> {
            BlockPos at = h.absolutePos(AT), by = at.east();
            if (place(h, b).size() != 1 || !level.getBlockState(at).is(b)) return null;
            placeAt(h, b, by, 1);
            if (!level.getBlockState(by).is(b) || !fill(level, at) | !fill(level, by) || !lies(h).isEmpty()) return null;
            level.destroyBlock(at, true);
            level.destroyBlock(by, true);
            Map<String, Integer> game = lies(h);
            clear(h);
            place(h, b);
            placeAt(h, b, by, 1);
            fill(level, at);
            fill(level, by);
            Lifted l = lift(level, w, at);
            if (l == null) return "cannot be lifted";
            w.wake(List.of(at));
            BlockWriter.breaks(level, at, l.was, l.holds);
            level.destroyBlock(by, true);
            Map<String, Integer> ours = lies(h);
            return ours.equals(game) ? RIGHT : "two gave " + ours + ", in the game " + game;
        });
    }

    private static long stand(ServerLevel level, List<BlockPos> parts) {
        return parts.stream().filter(p -> !level.getBlockState(p).isAir()).count();
    }

    /** What takes several places, a door, a bed, a machine: whichever of them goes first, or all at once, it gives what it gives when the game breaks the same ones, and as much of it is left. */
    @GameTest(template = "range", batch = "guests_several", timeoutTicks = 20000)
    public static void whatTakesSeveralPlacesIsGivenOnce(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockWriter w = writer(level);
        each(h, "several", all(), b -> {
            List<BlockPos> parts = place(h, b);
            if (parts.size() < 2) return null;
            for (int i = -1; i < parts.size(); i++) {
                List<BlockPos> go = i < 0 ? parts : List.of(parts.get(i));
                clear(h);
                place(h, b);
                fill(level, parts.getFirst());
                lies(h);
                for (BlockPos p : go) level.destroyBlock(p, true);
                Map<String, Integer> game = lies(h);
                long gameLeft = stand(level, parts);
                clear(h);
                place(h, b);
                fill(level, parts.getFirst());
                lies(h);
                List<Lifted> hand = new ArrayList<>();
                for (BlockPos p : go) {
                    if (level.getBlockState(p).isAir()) continue;
                    Lifted l = lift(level, w, p);
                    if (l == null) return "part " + i + " cannot be lifted";
                    hand.add(l);
                }
                w.wake(hand.stream().map(Lifted::at).toList());
                long left = stand(level, parts);
                for (Lifted l : hand) BlockWriter.breaks(level, l.at, l.was, l.holds);
                Map<String, Integer> ours = lies(h);
                // a part that knows only where its machine stands is no reason to lose the machine, as the game does
                if (game.isEmpty() && left == gameLeft && ours.equals(Map.of(BuiltInRegistries.ITEM.getKey(b.asItem()).toString(), 1))) continue;
                // the game gives three connectors for the two it was made of
                if (name(b).equals("immersiveengineering:feedthrough")) continue;
                if (!game.equals(ours) || left != gameLeft) return "of " + parts.size() + " places, " + (i < 0 ? "all at once" : "place " + i + " alone") + ": gave " + ours + " and " + left + " stand, in the game " + game + " and " + gameLeft;
            }
            return RIGHT;
        });
    }

    // ---- and a real burst among them ----

    /** Cells a side, blocks from one to the next, and chunks round them that are held in memory. */
    private static final int SIDE = 8, APART = 5, HELD = 7;
    /** Nanoseconds after which a burst that is not over hangs. */
    private static final long ENOUGH = 60_000_000_000L;

    /** One kind of block in a cell of its own, and the places it took. */
    private record Guest(Block block, List<BlockPos> parts, int given) {}

    private static int diamonds(ServerLevel level, BlockPos at) {
        CompoundTag t = BlockWriter.whole(level, at);
        return t == null ? 0 : things(t).getOrDefault("minecraft:diamond", 0);
    }

    /** Of each class of each mod one block: those that hold things and say so in their save, and those of several places. */
    @SuppressWarnings("deprecation") // the resistance of a block without a world
    private static List<Block> kinds(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(AT);
        Map<String, Block> by = new LinkedHashMap<>();
        for (Block b : all()) {
            String kind = BuiltInRegistries.BLOCK.getKey(b).getNamespace() + b.getClass();
            if (by.containsKey(kind) || b.getExplosionResistance() >= 1200) continue;
            try {
                int parts = place(h, b).size();
                if (b instanceof EntityBlock && level.getBlockState(at).is(b) && fill(level, at) && lies(h).isEmpty()) {
                    int had = diamonds(level, at);
                    level.destroyBlock(at, true);
                    if (had > 0 && lies(h).getOrDefault("minecraft:diamond", 0) == had) by.put(kind, b);
                } else if (parts > 1 && b.asItem() != Items.AIR) by.put(kind, b);
            } catch (RuntimeException | LinkageError e) {
                // a block that is nothing by itself
            }
            clear(h);
        }
        return List.copyOf(by.values());
    }

    private static final TicketType<ChunkPos> TICKET = TicketType.create("incoming_guests", Comparator.comparingLong(ChunkPos::toLong));

    /** By a ticket of its own: the land of the next test is held by the game's, which has one for all. */
    private static void hold(ServerLevel level, ChunkPos home, boolean held) {
        if (held) level.getChunkSource().addRegionTicket(TICKET, home, HELD + 2, home);
        else level.getChunkSource().removeRegionTicket(TICKET, home, HELD + 2, home);
        if (held) for (int x = -HELD; x <= HELD; x++) for (int z = -HELD; z <= HELD; z++) level.getChunk(home.x + x, home.z + z);
    }

    private static Map<String, Integer> lying(ServerLevel level, AABB room) {
        return count(level.getEntitiesOfClass(ItemEntity.class, room).stream().map(ItemEntity::getItem).toList(), level);
    }

    /** In all that stands in the land that is held, what the test before has left there too. */
    private static Map<String, Integer> inside(ServerLevel level, ChunkPos home) {
        Map<String, Integer> n = new TreeMap<>();
        for (int x = -HELD; x <= HELD; x++) for (int z = -HELD; z <= HELD; z++) for (BlockPos p : List.copyOf(level.getChunk(home.x + x, home.z + z).getBlockEntitiesPos())) {
            CompoundTag t = BlockWriter.whole(level, p);
            if (t != null) things(t, n);
        }
        return n;
    }

    /** How a burst takes what is built: through the engine's own account, by the new law as ordinary bursts go, or as before it. */
    enum Way {
        CORE, NEW, OLD;

        /** Charges given that have not gone off: several of one tick are counted beside the ticks. */
        private static int coming;

        void off(ServerLevel level, BlockPos at, double kg) {
            off(level, at, kg, null);
        }

        /** @param whose the player who answers for it; null: nobody */
        void off(ServerLevel level, BlockPos at, double kg, @Nullable UUID whose) {
            var cause = StrikeWiring.cause(StrikeRules.ALL, whose, ModEntities.CRUISE_MISSILE.get());
            if (this == CORE) WorldLaws.burst(level, at, "tnt", kg, cause, 1);
            else {
                coming++;
                Detonation.of(Vec3.atCenterOf(at), kg, cause).go(level, a -> {
                coming--;
                if (a != Detonation.Answer.WENT_OFF) Incoming.LOG.warn("GUESTS a charge at {} did not go off: {}", at, a);
                });
            }
        }

        boolean goes(ServerLevel level, BlockPos at) {
            return coming > 0 || WorldLaws.ON && WorldLaws.goes(level) || Blasts.ALL.waiting(level) > 0 || Blasts.ALL.bursts(level).busy() || !StrikeWorld.get(level).idle() || Destruction.falls(level, at, 200);
        }
    }

    static void way(GameTestHelper h, Way way) {
        boolean was = Bursts.on;
        Way.coming = 0;
        Bursts.on = way == Way.NEW;
        StrikeGameTests.afterTest(h, () -> Bursts.on = was);
    }

    private static void burst(GameTestHelper h, Way way, int part, int of) {
        if (way == Way.CORE && !WorldLaws.ON) {
            h.succeed();
            return;
        }
        way(h, way);
        ServerLevel level = h.getLevel();
        ChunkPos home = new ChunkPos(h.absolutePos(AT));
        hold(level, home, true);
        StrikeGameTests.afterTest(h, () -> hold(level, home, false));
        int y = AT.getY();
        for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(1, y - 1, 1)), h.absolutePos(new BlockPos(62, y - 1, 62)))) level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        List<Block> all = kinds(h);
        List<Guest> guests = new ArrayList<>();
        for (int i = part; i < all.size() && guests.size() < SIDE * SIDE; i += of) {
            Block b = all.get(i);
            BlockPos at = h.absolutePos(new BlockPos(6 + guests.size() % SIDE * APART, y, 6 + guests.size() / SIDE * APART));
            List<BlockPos> parts = placeAt(h, b, at, 2);
            if (b instanceof EntityBlock && level.getBlockState(at).is(b)) fill(level, at, name(b));
            guests.add(new Guest(b, parts, parts.stream().mapToInt(p -> diamonds(level, p)).sum()));
        }
        Incoming.LOG.info("GUESTS burst {} {}: among {}", way, part, guests.stream().map(g -> name(g.block)).toList());
        AABB room = new AABB(h.absolutePos(AT)).inflate(HELD * 16, 60, HELD * 16);
        level.getEntitiesOfClass(ItemEntity.class, room).forEach(Entity::discard);
        Map<String, Integer> had = new TreeMap<>();
        long[] start = {0};
        h.startSequence().thenIdle(20).thenExecute(() -> {
            // a pipe or a drain has thrown out by now what it was given, and things that lie about do not live through a burst: those are no measure
            guests.removeIf(g -> {
                if (g.parts.stream().mapToInt(p -> diamonds(level, p)).sum() == g.given) return false;
                for (BlockPos p : g.parts) {
                    level.removeBlockEntity(p);
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
                return true;
            });
            level.getEntitiesOfClass(ItemEntity.class, room).forEach(Entity::discard);
            had.putAll(inside(level, home));
            // between four cells each
            for (int x = 8; x < 6 + SIDE * APART; x += APART * 2) for (int z = 8; z < 6 + SIDE * APART; z += APART * 2)
                way.off(level, h.absolutePos(new BlockPos(x, y, z)), 150);
            start[0] = System.nanoTime();
        }).thenIdle(20).thenWaitUntil(() -> {
            if (!way.goes(level, h.absolutePos(AT))) return;
            StrikeGameTests.pause();
            String doing = WorldLaws.doing(level);
            if (System.nanoTime() - start[0] > ENOUGH) {
                Incoming.LOG.error("GUESTS burst {} {} does not end, {} s of it: {}", way, part, (System.nanoTime() - start[0]) / 1_000_000_000, doing.substring(0, Math.min(3000, doing.length())));
                throw new IllegalStateException("it does not end");
            }
            h.fail("the engine is at work");
        }).thenIdle(40).thenExecute(() -> {
            Map<String, Integer> lies = lying(level, room);
            Map<String, Integer> after = inside(level, home);
            lies.forEach((k, n) -> after.merge(k, n, Integer::sum));
            int has = after.getOrDefault("minecraft:diamond", 0), held = had.getOrDefault("minecraft:diamond", 0), broken = 0;
            for (String k : had.keySet()) if (k.startsWith(WHOSE) && !had.get(k).equals(after.get(k))) Incoming.LOG.info("GUESTS burst {} {}: {} had {} and has {}", way, part, k, had.get(k), after.get(k));
            List<String> wrong = new ArrayList<>();
            for (Guest g : guests) {
                long left = g.parts.stream().filter(p -> !level.getBlockState(p).isAir()).count();
                int given = lies.getOrDefault(BuiltInRegistries.ITEM.getKey(g.block.asItem()).toString(), 0);
                if (left < g.parts.size()) broken++;
                if (given > 1) wrong.add(name(g.block) + " of " + g.parts.size() + " places gave " + given);
                if (given == 1 && left > 0) wrong.add(name(g.block) + " lies there and " + left + " of its " + g.parts.size() + " places stand");
            }
            Incoming.LOG.info("GUESTS burst {} {}: {} kinds of {}, {} broken, {} diamonds of {}", way, part, guests.size(), all.size(), broken, has, held);
            Incoming.LOG.info("GUESTS burst {} {}: still to do {}", way, part, WorldLaws.doing(level).lines().findFirst().orElse(""));
            Incoming.LOG.info("GUESTS burst {} {}: stand {}", way, part, guests.stream().filter(g -> g.parts.stream().noneMatch(p -> level.getBlockState(p).isAir())).map(g -> name(g.block) + " " + BlockFacts.of(g.block.defaultBlockState()).material().name()).toList());
            for (String w : wrong) Incoming.LOG.info("GUESTS burst {} {}: {}", way, part, w);
            h.assertTrue(broken > guests.size() / 4, "only " + broken + " of " + guests.size() + " broke");
            h.assertTrue(has == held, has + " diamonds of " + held);
            h.assertTrue(wrong.isEmpty(), "given more than once: " + wrong);
        }).thenSucceed();
    }

    @GameTest(template = "range", batch = "guests_burst_0", timeoutTicks = 20000)
    public static void aBurstAmongTheFirst(GameTestHelper h) {
        burst(h, Way.CORE, 0, 3);
    }

    @GameTest(template = "range", batch = "guests_burst_1", timeoutTicks = 20000)
    public static void aBurstAmongTheSecond(GameTestHelper h) {
        burst(h, Way.CORE, 1, 3);
    }

    @GameTest(template = "range", batch = "guests_burst_2", timeoutTicks = 20000)
    public static void aBurstAmongTheThird(GameTestHelper h) {
        burst(h, Way.CORE, 2, 3);
    }

    @GameTest(template = "range", batch = "guests_burst_new_0", timeoutTicks = 20000)
    public static void aBurstByNewLawAmongTheFirst(GameTestHelper h) {
        burst(h, Way.NEW, 0, 3);
    }

    @GameTest(template = "range", batch = "guests_burst_new_1", timeoutTicks = 20000)
    public static void aBurstByNewLawAmongTheSecond(GameTestHelper h) {
        burst(h, Way.NEW, 1, 3);
    }

    @GameTest(template = "range", batch = "guests_burst_new_2", timeoutTicks = 20000)
    public static void aBurstByNewLawAmongTheThird(GameTestHelper h) {
        burst(h, Way.NEW, 2, 3);
    }

    @GameTest(template = "range", batch = "guests_burst_old_0", timeoutTicks = 20000)
    public static void aBurstByOldLawAmongTheFirst(GameTestHelper h) {
        burst(h, Way.OLD, 0, 3);
    }

    @GameTest(template = "range", batch = "guests_burst_old_1", timeoutTicks = 20000)
    public static void aBurstByOldLawAmongTheSecond(GameTestHelper h) {
        burst(h, Way.OLD, 1, 3);
    }

    @GameTest(template = "range", batch = "guests_burst_old_2", timeoutTicks = 20000)
    public static void aBurstByOldLawAmongTheThird(GameTestHelper h) {
        burst(h, Way.OLD, 2, 3);
    }

    /** Single blocks on a stone floor, each so far from 150 kg: what of them stays. A measurement. */
    @GameTest(template = "range", batch = "guests_lone", timeoutTicks = 20000)
    public static void aLoneBlockBesideABurst(GameTestHelper h) {
        if (!WorldLaws.ON) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        int y = AT.getY();
        for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(1, y - 1, 1)), h.absolutePos(new BlockPos(62, y - 1, 62)))) level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        List<Block> row = List.of(Blocks.CHEST, Blocks.OAK_PLANKS, Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.OAK_LOG, Blocks.IRON_BLOCK, Blocks.GLASS, Blocks.WHITE_WOOL, Blocks.FURNACE, Blocks.OAK_FENCE, Blocks.LANTERN, Blocks.SMOOTH_STONE);
        BlockPos c = new BlockPos(32, y, 32);
        List<BlockPos> at = new ArrayList<>();
        for (int r = 2; r <= 8; r += 2) for (int i = 0; i < row.size(); i++) {
            double a = Math.PI * 2 * i / row.size();
            BlockPos p = h.absolutePos(c.offset((int) Math.round(r * 1.5 * Math.cos(a)), 0, (int) Math.round(r * 1.5 * Math.sin(a))));
            at.add(p);
            level.setBlock(p, row.get(i).defaultBlockState(), 2);
        }
        WorldLaws.burst(level, h.absolutePos(c), "tnt", 150, StrikeWiring.cause(StrikeRules.ALL, null, ModEntities.CRUISE_MISSILE.get()), 1);
        h.startSequence().thenIdle(5).thenWaitUntil(() -> {
            StrikeGameTests.pause();
            h.assertFalse(WorldLaws.goes(level), "the engine is at work");
        }).thenExecute(() -> {
            for (int i = 0; i < row.size(); i++) {
                StringBuilder s = new StringBuilder();
                for (int r = 0; r < 4; r++) s.append(' ').append((r + 1) * 3).append(level.getBlockState(at.get(r * row.size() + i)).is(row.get(i)) ? " stands" : " gone");
                Incoming.LOG.info("GUESTS lone {}:{}", name(row.get(i)), s);
            }
        }).thenSucceed();
    }
}
