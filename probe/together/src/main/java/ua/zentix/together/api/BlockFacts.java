package ua.zentix.together.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a block is to every part, one answer a state. {@code kg}: mass of the wall it stands for, not of a solid cubic metre;
 * {@code fuel}: kg of it that burn; {@code alive}: green wood and leaves, which hardly do; {@code strength}: impulse that breaks it over that of a wall one brick thick (est., game numbers).
 */
public record BlockFacts(Kind kind, float kg, float fuel, float strength, boolean alive) {
    public enum Kind { NONE, GLASS, PLANKS, LOG, STONE, SOIL }

    private static final Map<BlockState, BlockFacts> KNOWN = new ConcurrentHashMap<>();
    private static final BlockFacts NOTHING = new BlockFacts(Kind.NONE, 0, 0, 0, false);

    public static BlockFacts of(BlockState s) { return s.isAir() ? NOTHING : KNOWN.computeIfAbsent(s, BlockFacts::read); }

    /** Built: may break and fall. The ground is not. */
    public boolean built() { return kind != Kind.NONE && kind != Kind.SOIL; }

    private static BlockFacts read(BlockState s) {
        Block b = s.getBlock(); SoundType t = s.getSoundType();
        if (b instanceof BaseFireBlock || s.canBeReplaced()) return NOTHING;
        if (t == SoundType.GLASS) return new BlockFacts(Kind.GLASS, 10, 0, .02f, false);
        if (s.is(BlockTags.LOGS)) return new BlockFacts(Kind.LOG, 120, 110, .9f, false);
        if (t == SoundType.WOOD || t == SoundType.CHERRY_WOOD) { boolean half = b instanceof SlabBlock || b instanceof StairBlock; return new BlockFacts(Kind.PLANKS, half ? 45 : 60, half ? 40 : 55, .55f, false); }
        if (s.is(BlockTags.DIRT) || t == SoundType.GRASS || t == SoundType.GRAVEL || t == SoundType.SAND) return new BlockFacts(Kind.SOIL, 1600, 0, 3, false);
        return new BlockFacts(Kind.STONE, 400, 0, 1.4f, false);
    }
}
