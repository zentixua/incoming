package ua.zentix.incoming;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.loading.LoadingModList;

/**
 * The game's registries for a unit test that needs blocks, items or entity types. All tests of a process share them, so whoever is first starts them for all:
 * without the list of mods, which NeoForge's feature flags read, {@code Blocks} would fail for every test after it.
 */
public final class GameRegistries {
    private GameRegistries() {}

    public static void start() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    /** With the numbers of block states too, which the game gives out only after its mods have loaded. */
    public static void startWithStateIds() {
        start();
        if (Block.BLOCK_STATE_REGISTRY.size() == 0)
            for (Block block : BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(Block.BLOCK_STATE_REGISTRY::add);
    }
}
