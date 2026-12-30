package ua.zentix.incoming.mixin.client;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A section made ahead takes over the colours of the one it replaces. Reason: only its constructor takes them, and that counts all 4096 blocks anew. */
@Mixin(LevelChunkSection.class)
public interface SectionBiomes {
    @Accessor("biomes")
    void incoming$biomes(PalettedContainerRO<Holder<Biome>> biomes);
}
