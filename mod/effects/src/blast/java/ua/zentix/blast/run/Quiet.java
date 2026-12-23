package ua.zentix.blast.run;

import java.lang.reflect.Field;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * Takes the puff and the bang from a game explosion that is shown by us: its packet still goes to every client, for the push it gives. Air
 * has no block particles, and the game's empty sound is silent, so nothing on the client has to be changed.
 */
final class Quiet {
    private static final Field SMALL = ObfuscationReflectionHelper.findField(Explosion.class, "smallExplosionParticles"),
            LARGE = ObfuscationReflectionHelper.findField(Explosion.class, "largeExplosionParticles"), SOUND = ObfuscationReflectionHelper.findField(Explosion.class, "explosionSound");
    private static final ParticleOptions NONE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AIR.defaultBlockState());

    private Quiet() {}

    static boolean is(Explosion x) {
        return x.getExplosionSound() != null && x.getExplosionSound().value() == SoundEvents.EMPTY;
    }

    static void make(Explosion x) {
        try {
            SMALL.set(x, NONE);
            LARGE.set(x, NONE);
            SOUND.set(x, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EMPTY));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
