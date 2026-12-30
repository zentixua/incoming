package ua.zentix.scene.light;

import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class WorldLightTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    /** A house that falls among Voxy's land, where the client holds no chunk: the game's engine still had darkness of a chunk that went, and its blocks lay black on the grass. */
    @Test
    void whereNoChunkIsHeldTheSkyIsOpen() {
        BlockPos here = new BlockPos(20, 1, 38), far = new BlockPos(420, 1, 38);
        ClientLevel level = mock(ClientLevel.class);
        ClientChunkCache chunks = mock(ClientChunkCache.class);
        when(level.getChunkSource()).thenReturn(chunks);
        when(chunks.hasChunk(1, 2)).thenReturn(true);
        int cellar = LightTexture.pack(7, 0);
        try (var game = mockStatic(LevelRenderer.class)) {
            game.when(() -> LevelRenderer.getLightColor(any(), any())).thenReturn(cellar);
            assertEquals(LightTexture.FULL_SKY, WorldLight.at(level, far));
            assertEquals(cellar, WorldLight.at(level, here), "a held chunk's own light");
        }
    }
}
