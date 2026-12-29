package ua.zentix.fire.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.Base;
import ua.zentix.base.api.Wind;

/** A glowing speck the fire carries up: it goes with the gas, then with the wind, and cools from yellow to dark red. */
final class Ember extends TextureSheetParticle {
    /** Further than this a speck is less than a pixel, m. */
    private static final double SEEN = 64;
    private static final ResourceLocation PARTICLES = ResourceLocation.withDefaultNamespace("textures/atlas/particles.png");
    private final double windX, windZ;
    /** Every one born by now goes when the air is cleared. */
    private static int clearings;
    private final int born = clearings;

    private Ember(ClientLevel level, Vec3 at, TextureAtlas atlas) {
        super(level, at.x, at.y, at.z);
        setSprite(atlas.getSprite(Base.id("ember")));
        // presentation: twice a real one, or it would not be seen
        quadSize = .015f + .02f * random.nextFloat();
        lifetime = 16 + random.nextInt(36);
        hasPhysics = false;
        Wind wind = Wind.at(level).low();
        windX = wind.x() * wind.speed() / 20;
        windZ = wind.z() * wind.speed() / 20;
        xd = random.nextGaussian() * .02;
        zd = random.nextGaussian() * .02;
        yd = .08 + .12 * random.nextDouble();
        cool();
    }

    static void clear() {
        clearings++;
    }

    static void fly(ClientLevel level, Vec3 at) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.particles().get() == ParticleStatus.MINIMAL || at.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > SEEN * SEEN) return;
        if (mc.getTextureManager().getTexture(PARTICLES) instanceof TextureAtlas atlas) mc.particleEngine.add(new Ember(level, at, atlas));
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime || born != clearings) {
            remove();
            return;
        }
        xd += (windX - xd) * .06 + random.nextGaussian() * .012;
        zd += (windZ - zd) * .06 + random.nextGaussian() * .012;
        yd += (.03 - yd) * .04 + random.nextGaussian() * .008;
        move(xd, yd, zd);
        cool();
    }

    private void cool() {
        float left = 1 - (float) age / lifetime;
        rCol = Math.min(1, .65f + left);
        gCol = .85f * left * (float) Math.sqrt(left) + .08f;
        bCol = .3f * left * left * left;
        alpha = Math.min(1, 4 * left);
    }

    @Override
    protected int getLightColor(float partial) {
        return LightTexture.FULL_BRIGHT;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
