package ua.zentix.incoming.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundChunksBiomesPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.RuinsAhead;
import ua.zentix.incoming.client.SectionMarks;
import ua.zentix.incoming.client.VoxyIngest;
import ua.zentix.incoming.client.WaveFalls;

/**
 * A chunk the client already has, sent again whole, is drawn anew only where it changed ({@link SectionMarks}). Vanilla marks
 * every section of it with all their neighbours, once for the blocks, once for each layer of light and once for the biomes.
 * <p>
 * Why it is ours: vanilla hardly ever sends a chunk twice, while a nuclear wave sends a city's chunks again with their ruins
 * ({@code work/ChunkDelivery}): hundreds of thousands of marks in the first 3 s, a thousand sections built, 7 FPS on an RTX
 * 4060. What is drawn does not change; a chunk that is new to the client goes the vanilla way.
 */
@Mixin(ClientPacketListener.class)
public abstract class ChunkMarksMixin {
    @Shadow
    private ClientLevel level;

    @Unique
    @Nullable
    private SectionMarks.Shot incoming$before;
    /** Masks of the sections of the chunk just read; null: it is new to the client. */
    @Unique
    @Nullable
    private int[] incoming$changed;
    /** The same of the chunk whose light comes in now: its light waits in a queue, later packets for the chunk behind it. */
    @Unique
    @Nullable
    private int[] incoming$lighting;
    /** What the layer of light just read touches. */
    @Unique
    private int incoming$lit;
    /** The packet of biomes being read: its chunks, and what of them and round them has a colour. */
    @Unique
    private final LongOpenHashSet incoming$repainted = new LongOpenHashSet();
    @Unique
    @Nullable
    private SectionMarks.Coloured incoming$coloured;

    /** The packet being read; the network's thread only hands it on. */
    @Unique
    @Nullable
    private ClientboundLevelChunkWithLightPacket incoming$reading;

    @Inject(method = "handleLevelChunkWithLight", at = @At("HEAD"))
    private void incoming$reading(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) incoming$reading = packet;
    }

    @Inject(method = "updateLevelChunk", at = @At("HEAD"))
    private void incoming$before(int x, int z, ClientboundLevelChunkPacketData data, CallbackInfo ci) {
        incoming$changed = null;
        LevelChunk held = level.getChunkSource().getChunk(x, z, false);
        incoming$before = held == null ? null : SectionMarks.Shot.of(held, RuinsAhead.ours(x, z));
        SectionMarks.reads(held, incoming$before);
    }

    @Inject(method = "updateLevelChunk", at = @At("RETURN"))
    private void incoming$compare(int x, int z, ClientboundLevelChunkPacketData data, CallbackInfo ci) {
        SectionMarks.Shot before = incoming$before;
        incoming$before = null;
        SectionMarks.reads(null, null);
        LevelChunk held = before == null ? null : level.getChunkSource().getChunk(x, z, false);
        if (held != null) {
            // before anything is compared or drawn: its houses may be pieces by now
            boolean late = RuinsAhead.late(held, incoming$reading);
            incoming$changed = before.changed(held);
            if (!late) RuinsAhead.arrived(held);
            VoxyIngest.changed(held, incoming$changed);
        } else {
            RuinsAhead.anew(new ChunkPos(x, z));
            WaveFalls.comes(x, z);
        }
        incoming$reading = null;
    }

    @Inject(method = "handleForgetLevelChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;drop(Lnet/minecraft/world/level/ChunkPos;)V"))
    private void incoming$leaving(ClientboundForgetLevelChunkPacket packet, CallbackInfo ci) {
        VoxyIngest.leaving(level, packet.pos());
        RuinsAhead.anew(packet.pos());
    }

    @ModifyArg(method = "handleLevelChunkWithLight", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;queueLightUpdate(Ljava/lang/Runnable;)V"))
    private Runnable incoming$withItsMasks(Runnable light) {
        int[] masks = incoming$changed;
        incoming$changed = null;
        if (masks == null) return light;
        return () -> {
            incoming$lighting = masks;
            try {
                light.run();
            } finally {
                incoming$lighting = null;
            }
        };
    }

    @WrapOperation(method = "enableChunkLight", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;setSectionDirtyWithNeighbors(III)V"))
    private void incoming$markChanged(ClientLevel level, int x, int y, int z, Operation<Void> mark) {
        if (incoming$lighting == null) mark.call(level, x, y, z);
        else SectionMarks.mark(level, x, y, z, incoming$lighting[level.getSectionIndexFromSectionY(y)]);
    }

    @WrapOperation(method = "readSectionList", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;queueSectionData(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/SectionPos;Lnet/minecraft/world/level/chunk/DataLayer;)V"))
    private void incoming$compareLight(LevelLightEngine engine, LightLayer layer, SectionPos pos, @Nullable DataLayer now, Operation<Void> queue) {
        DataLayer was = engine.getLayerListener(layer).getDataLayerData(pos);
        incoming$lit = now == null ? SectionMarks.ALL : SectionMarks.light(was, now, layer == LightLayer.BLOCK);
        queue.call(engine, layer, pos, now);
    }

    @WrapOperation(method = "readSectionList", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;setSectionDirtyWithNeighbors(III)V"))
    private void incoming$markLit(ClientLevel level, int x, int y, int z, Operation<Void> mark) {
        if (incoming$lit == SectionMarks.ALL) mark.call(level, x, y, z);
        else SectionMarks.mark(level, x, y, z, incoming$lit);
    }

    @Inject(method = "handleChunksBiomes", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ClientboundChunksBiomesPacket;chunkBiomeData()Ljava/util/List;", ordinal = 0))
    private void incoming$repaint(ClientboundChunksBiomesPacket packet, CallbackInfo ci) {
        incoming$repainted.clear();
        for (var chunk : packet.chunkBiomeData()) incoming$repainted.add(chunk.pos().toLong());
        incoming$coloured = new SectionMarks.Coloured(level);
    }

    /** New biomes: only what they colour is drawn anew. In a town that is the odd lawn and tree, not every floor and wall. */
    @WrapWithCondition(method = "handleChunksBiomes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;setSectionDirty(III)V"))
    private boolean incoming$coloured(LevelRenderer renderer, int x, int y, int z) {
        return (incoming$coloured == null || incoming$coloured.redrawn(x, y, z, incoming$repainted.contains(ChunkPos.asLong(x, z)))) && !RuinsAhead.later(x, y, z, x, y, z);
    }

    @Inject(method = "handleChunksBiomes", at = @At("RETURN"))
    private void incoming$repainted(ClientboundChunksBiomesPacket packet, CallbackInfo ci) {
        incoming$coloured = null;
    }
}
