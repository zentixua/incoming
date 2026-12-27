package ua.zentix.base.inside;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.Material;

/** Facts of every block state: data where a pack or a mod gives them, else a guess from the block's own traits. */
public final class Facts {
    /** What data may say of a block; the rest is guessed. */
    private record Given(Optional<Material> material, Optional<Float> fuel, Optional<Boolean> alive) {
        static final Codec<Material> MATERIAL = Codec.STRING.comapFlatMap(
                n -> Optional.ofNullable(Material.named(n)).map(DataResult::success).orElseGet(() -> DataResult.error(() -> "no material " + n)), Material::name);
        static final Codec<Given> CODEC = RecordCodecBuilder.create(i -> i.group(
                MATERIAL.optionalFieldOf("material").forGetter(Given::material),
                Codec.floatRange(0, 10_000).optionalFieldOf("fuel").forGetter(Given::fuel),
                Codec.BOOL.optionalFieldOf("alive").forGetter(Given::alive)
        ).apply(i, Given::new));
    }

    /** Clients get it: laws run there too, for the picture. */
    private static final DataMapType<Block, Given> MAP = DataMapType.builder(Base.id("facts"), Registries.BLOCK, Given.CODEC).synced(Given.CODEC, false).build();

    /** Share of wood that burns away; the rest is char and ash (est.). */
    private static final float BURNS = .9f;

    /** By state number. An answer is an immutable object, so threads may race to write the same one. */
    private static volatile BlockFacts[] known = new BlockFacts[0];

    private Facts() {}

    public static void register(IEventBus bus) {
        bus.addListener((RegisterDataMapTypesEvent e) -> e.register(MAP));
        NeoForge.EVENT_BUS.addListener((DataMapsUpdatedEvent e) -> known = new BlockFacts[0]);
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> known = new BlockFacts[0]);
    }

    public static BlockFacts of(BlockState state) {
        if (state.isAir()) return BlockFacts.AIR;
        BlockFacts[] all = known;
        if (all.length == 0) known = all = new BlockFacts[Block.BLOCK_STATE_REGISTRY.size()];
        int id = Block.getId(state);
        BlockFacts f = all[id];
        return f != null ? f : (all[id] = read(state));
    }

    private static BlockFacts read(BlockState s) {
        Given given = s.getBlockHolder().getData(MAP);
        Material m = given != null && given.material.isPresent() ? given.material.get() : guess(s);
        boolean wet = !s.getFluidState().isEmpty();
        if (m.form() == Material.Form.VOID) return wet ? BlockFacts.LIQUID : BlockFacts.AIR;
        float share = share(s, m);
        boolean alive = given != null && given.alive.isPresent() ? given.alive.get() : m == Material.LEAVES || m == Material.PLANT && !(s.getBlock() instanceof DeadBushBlock);
        float fuel = given != null && given.fuel.isPresent() ? given.fuel.get() : burns(s) ? (float) (m.mass() * share * BURNS) : 0;
        return new BlockFacts(m, share, fuel, alive, wet);
    }

    @SuppressWarnings("deprecation") // vanilla's own flag, no replacement without a world
    private static boolean burns(BlockState s) {
        try {
            return s.ignitedByLava() || s.getFlammability(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP) > 0;
        } catch (RuntimeException e) { // a block of another mod that must see its world to answer
            return false;
        }
    }

    private static float share(BlockState s, Material m) {
        if (m.form() == Material.Form.LOOSE || m.form() == Material.Form.CROWN || m.form() == Material.Form.PANE) return 1;
        if (s.getBlock() instanceof SlabBlock) return s.getValue(SlabBlock.TYPE) == SlabType.DOUBLE ? 1 : .5f;
        return s.getBlock() instanceof StairBlock ? .75f : 1;
    }

    @SuppressWarnings("deprecation") // the sound of a state without a world: what a block is made of, for blocks of any mod
    private static Material guess(BlockState s) {
        Block b = s.getBlock();
        SoundType sound = s.getSoundType();
        if (b instanceof BaseFireBlock || b instanceof LiquidBlock || b instanceof BubbleColumnBlock) return Material.AIR;
        // what no explosion of the game breaks (obsidian, an anvil, bedrock) stands; what one walks through there (light, the End's portal) is not there for a wave
        if (b.getExplosionResistance() >= 1200) return open(s) ? Material.AIR : Material.FIRM;
        // no tool breaks it, an explosion does: the Nether's portal, a moving piston
        if (b.defaultDestroyTime() < 0) return open(s) ? Material.TRIFLE : Material.FIRM;
        if (s.is(BlockTags.LEAVES)) return Material.LEAVES;
        if (b instanceof BushBlock || b instanceof VineBlock || b instanceof GrowingPlantBlock || b instanceof SugarCaneBlock || b instanceof BambooStalkBlock) return Material.PLANT;
        if (b instanceof DoorBlock || b instanceof TrapDoorBlock) return Material.DOOR;
        if (s.is(Tags.Blocks.GLASS_BLOCKS) || s.is(Tags.Blocks.GLASS_PANES) || sound == SoundType.GLASS && !b.hasDynamicShape() && s.instrument() == NoteBlockInstrument.HAT) return Material.GLASS;
        if (s.is(BlockTags.FENCES) || s.is(BlockTags.FENCE_GATES) || b instanceof IronBarsBlock || b instanceof LadderBlock || b instanceof ChainBlock) return Material.FENCE;
        if (open(s)) return Material.TRIFLE;
        boolean wood = sound == SoundType.WOOD || sound == SoundType.CHERRY_WOOD || sound == SoundType.BAMBOO_WOOD || sound == SoundType.NETHER_WOOD
                || sound == SoundType.STEM || s.instrument() == NoteBlockInstrument.BASS;
        if (s.is(BlockTags.LOGS)) return Material.LOG;
        if (wood) return b instanceof EntityBlock ? Material.GOODS : Material.BOARDS;
        if (s.is(BlockTags.MINEABLE_WITH_SHOVEL)) return Material.SOIL;
        if (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER) || s.is(Tags.Blocks.STONES) || s.is(Tags.Blocks.ORES) || land(b)) return Material.ROCK;
        if (sound == SoundType.METAL || sound == SoundType.COPPER || sound == SoundType.NETHERITE_BLOCK || sound == SoundType.ANVIL) return Material.METAL;
        return s.requiresCorrectToolForDrops() ? Material.MASONRY : Material.GOODS;
    }

    /** Rock that whole layers of the world are made of, though no tag of stone names it. */
    private static boolean land(Block b) {
        return b == Blocks.SANDSTONE || b == Blocks.RED_SANDSTONE || b == Blocks.END_STONE || b == Blocks.TERRACOTTA || b == Blocks.WHITE_TERRACOTTA || b == Blocks.ORANGE_TERRACOTTA
                || b == Blocks.YELLOW_TERRACOTTA || b == Blocks.BROWN_TERRACOTTA || b == Blocks.RED_TERRACOTTA || b == Blocks.LIGHT_GRAY_TERRACOTTA;
    }

    /** One walks through it. */
    private static boolean open(BlockState s) {
        try {
            return s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        } catch (RuntimeException e) { // as in burns
            return false;
        }
    }
}
