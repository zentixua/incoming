package ua.zentix.incoming.client.nuclear;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.incoming.client.fx.Fragments;
import ua.zentix.incoming.nuclear.radiation.Shielding;

/**
 * What a block is once the wave has torn it off: a wave over a town tears off tens of thousands within a second, of a few hundred kinds, and a dozen questions to tags and
 * shapes for each were a tenth of the client's tick. So a kind of block is asked once.
 *
 * @param kg       mass of the block ({@link Shielding#density}: a block is a metre)
 * @param material density of what it is made of, kg/m³ ({@link Shielding#material})
 * @param window   glass ({@link Shielding#window})
 * @param ground   natural ground or rock ({@link NukeDust#ground})
 * @param kind     what its pieces are
 */
record TornMatter(double kg, double material, boolean window, boolean ground, Fragments.Kind kind) {
    /** Render thread alone; put anew when the tags change ({@link #forget}, any thread). */
    private static volatile Reference2ObjectOpenHashMap<BlockState, TornMatter> known = new Reference2ObjectOpenHashMap<>();

    static TornMatter of(LevelReader level, BlockPos at, BlockState s) {
        // shape or sound by the place or by what is stored there (a copycat, bamboo): asked each time
        if (s.getBlock().hasDynamicShape() || s.hasOffsetFunction() || s.hasBlockEntity()) return asked(level, at, s);
        var map = known;
        TornMatter m = map.get(s);
        if (m == null) map.put(s, m = asked(level, at, s));
        return m;
    }

    private static TornMatter asked(LevelReader level, BlockPos at, BlockState s) {
        return new TornMatter(Shielding.density(level, at, s), Shielding.material(level, at, s), Shielding.window(level, at, s), NukeDust.ground(s), Fragments.Kind.of(level, at, s));
    }

    /** Tags are what most of it is read from. */
    public static void forget() {
        known = new Reference2ObjectOpenHashMap<>();
    }
}
