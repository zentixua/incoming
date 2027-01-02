package ua.zentix.base.api;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Blocks that are only themselves: nothing in them, no water, no place of a villager's, and their code does nothing as they come or go, nor as something beside them changes. Known by the code of the block itself, so a mod's stone is as plain
 * as the game's. Any thread.
 */
public final class Plain {
    private static final Set<String> COMES = Set.of("onPlace", "onRemove", "onBlockStateChange"), SHAPE = Set.of("updateShape"), SIGNAL = Set.of("neighborChanged", "onNeighborChange");
    private static final int KNOWN = 1, PLAIN = 2;
    /** What a block does when one beside it changes: it takes another shape or falls; it is told of it. */
    static final int SHAPES = 4, SIGNALS = 8;
    private static final int PLACE = 16;
    private static final Map<Class<?>, Integer> CODE = new ConcurrentHashMap<>();
    /** By the game's number of the state; 0: not asked yet. */
    private static volatile byte[] states = new byte[0];

    private Plain() {}

    /** It may come and go past the world, if those beside it are told. Air is plain. */
    public static boolean is(BlockState state) {
        return (of(state) & PLAIN) != 0;
    }

    /** It may do something when a block beside it changes. */
    public static boolean reacts(BlockState state) {
        return reaction(state) != 0;
    }

    /** {@link #SHAPES} and {@link #SIGNALS}. */
    static int reaction(BlockState state) {
        return state.isAir() ? 0 : of(state) & (SHAPES | SIGNALS);
    }

    /** A bed, a bell, a workplace: villagers know it. */
    static boolean place(BlockState state) {
        return !state.isAir() && (of(state) & PLACE) != 0;
    }

    private static int of(BlockState state) {
        int id = Block.BLOCK_STATE_REGISTRY.getId(state);
        byte[] all = states;
        if (id < 0) return make(state);
        if (id >= all.length) states = all = new byte[Block.BLOCK_STATE_REGISTRY.size()];
        // whoever is second finds the same
        return all[id] != 0 ? all[id] : (all[id] = (byte) make(state));
    }

    private static int make(BlockState state) {
        if (state.isAir()) return KNOWN | PLAIN;
        int code = CODE.computeIfAbsent(state.getBlock().getClass(), Plain::code);
        boolean wet = !state.getFluidState().isEmpty();
        boolean place = PoiTypes.hasPoi(state);
        if (state.hasBlockEntity() || wet || place) code &= ~PLAIN;
        if (place) code |= PLACE;
        return wet ? code | SHAPES | SIGNALS : code;
    }

    private static int code(Class<?> block) {
        boolean comes = false, shapes = false, signals = false;
        try {
            for (Class<?> c = block; c != null && c != Block.class; c = c.getSuperclass()) for (Method m : c.getDeclaredMethods()) {
                comes |= COMES.contains(m.getName());
                shapes |= SHAPE.contains(m.getName());
                signals |= SIGNAL.contains(m.getName());
            }
        } catch (LinkageError e) {
            // it names something that is not there on this side: taken for one that does
            comes = shapes = signals = true;
        }
        return KNOWN | (comes ? 0 : PLAIN) | (shapes ? SHAPES : 0) | (signals ? SIGNALS : 0);
    }
}
