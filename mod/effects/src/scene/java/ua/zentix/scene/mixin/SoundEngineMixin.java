package ua.zentix.scene.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Options;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.scene.sound.Loud;

/**
 * The engine ends every volume at 1 in a private method no event goes through; a {@link Loud} sound ends at its own bound. Only ours are.
 */
@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
    @Shadow
    @Final
    private Options options;

    @WrapOperation(method = {"play", "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundEngine;calculateVolume(FLnet/minecraft/sounds/SoundSource;)F"))
    private float zentix$loud(SoundEngine engine, float volume, SoundSource source, Operation<Float> game, @Local(argsOnly = true) SoundInstance sound) {
        float v = game.call(engine, volume, source);
        return sound instanceof Loud loud && loud.most() > 1 && v >= 1 ? Math.min(loud.most(), volume * options.getSoundSourceVolume(source)) : v;
    }
}
