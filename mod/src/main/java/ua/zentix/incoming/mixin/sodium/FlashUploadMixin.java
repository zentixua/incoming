package ua.zentix.incoming.mixin.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.caffeinemc.mods.sodium.client.gl.arena.GlBufferArena;
import net.caffeinemc.mods.sodium.client.gl.arena.PendingUpload;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import net.caffeinemc.mods.sodium.client.util.NativeBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.incoming.client.sodium.FlashUploads;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Sections whose vertices are already on the card ({@link FlashUploads}) are not uploaded again with their result. Both hooks or none: with one alone the vertices would
 * go twice or not at all.
 */
@Mixin(value = RenderRegionManager.class, remap = false)
public abstract class FlashUploadMixin implements FlashUploads.Takes {
    private static final String UPLOAD = "uploadResults(Lnet/caffeinemc/mods/sodium/client/gl/device/CommandList;Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;Ljava/util/Collection;)V";

    @WrapOperation(method = UPLOAD, at = @At(value = "NEW", target = "(Lnet/caffeinemc/mods/sodium/client/util/NativeBuffer;)Lnet/caffeinemc/mods/sodium/client/gl/arena/PendingUpload;", ordinal = 0), require = 1)
    private PendingUpload incoming$there(NativeBuffer vertices, Operation<PendingUpload> make, @Share("there") LocalRef<Set<PendingUpload>> there) {
        PendingUpload done = FlashUploads.take(vertices);
        if (done == null) return make.call(vertices);
        if (there.get() == null) there.set(Collections.newSetFromMap(new IdentityHashMap<>()));
        there.get().add(done);
        return done;
    }

    @WrapOperation(method = UPLOAD, at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gl/arena/GlBufferArena;upload(Lnet/caffeinemc/mods/sodium/client/gl/device/CommandList;Ljava/util/stream/Stream;F)Z", ordinal = 0), require = 1)
    private boolean incoming$rest(GlBufferArena arena, CommandList commands, Stream<PendingUpload> uploads, float fill, Operation<Boolean> upload,
                                  @Share("there") LocalRef<Set<PendingUpload>> there) {
        Set<PendingUpload> done = there.get();
        return upload.call(arena, commands, done == null ? uploads : uploads.filter(u -> !done.contains(u)), fill);
    }
}
