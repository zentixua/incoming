package ua.zentix.incoming;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.util.List;
import java.util.Map;

/**
 * The game's registries for a test of code that holds blocks or items: {@code @ExtendWith(Vanilla.class)}. FML is not in a unit
 * test, so NeoForge's feature flags get an empty list of mods; without it the blocks fail to initialize, for every later test
 * of the process too.
 */
public final class Vanilla implements BeforeAllCallback {
    @Override
    public void beforeAll(ExtensionContext context) {
        boot();
    }

    private static synchronized void boot() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        // NeoForge numbers the block states when it freezes the registries, which nobody does here
        if (Block.BLOCK_STATE_REGISTRY.size() == 0) {
            for (Block block : BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(Block.BLOCK_STATE_REGISTRY::add);
        }
    }
}
