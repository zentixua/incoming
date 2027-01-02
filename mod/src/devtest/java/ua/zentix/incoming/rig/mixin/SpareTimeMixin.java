package ua.zentix.incoming.rig.mixin;

import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.exam.Exam;

import java.util.function.BooleanSupplier;

/** The game writes chunks that were let go in what is left of a tick, up to all fifty milliseconds of it: no cost of the scene that happens to be played then, so the exam ({@link Exam}) takes it out of its ticks. */
@Mixin(ChunkMap.class)
abstract class SpareTimeMixin {
    @Unique
    private long incoming$from;

    @Inject(method = "processUnloads", at = @At("HEAD"))
    private void incoming$begin(BooleanSupplier hasTime, CallbackInfo ci) {
        incoming$from = System.nanoTime();
    }

    @Inject(method = "processUnloads", at = @At("RETURN"))
    private void incoming$end(BooleanSupplier hasTime, CallbackInfo ci) {
        Exam.spare += System.nanoTime() - incoming$from;
    }
}
