package ua.zentix.incoming.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import ua.zentix.blast.client.BlastSound;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.far.FarRenderer;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.particle.Fx;
import ua.zentix.incoming.client.sound.BlastSounds;
import ua.zentix.incoming.nuclear.model.ChemicalFront;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

/**
 * What a strike asks the world on the client thread as it lands, asked at world entry about the player's surroundings and thrown away: rays
 * of its fragments, litter its wave tears off and its flight, sound's way to the ear, the trails of burning pieces. Clods, bits of blocks and
 * sparks fly in the game's own lists, without size or light, for other mods take part there. Nothing is seen or heard; Java runs all this slowly until it has run it many times, and the first strike of a session took 100 ms of a frame for it. A
 * little every frame; the log line at its end names the longest step.
 */
public final class StrikeRehearsal {
    /** A frame's share, ns, and the whole of it (est.: most of the code is compiled by then). */
    static final long FRAME = 1_000_000, ALL = 600_000_000;
    private static final int STEPS = 5;
    private static final String[] NAMES = {"trails", "fragments", "litter", "sound", "pieces"};
    private static final long[] LONGEST = new long[STEPS];
    private static final FxQuads QUADS = new FxQuads();
    private static long spent;
    private static int turn, thrown, laid;
    /** Throws of {@link #pieces}: their ticks are the game's, outside a frame's share. The first of them with a spark, for which all of the layer is drawn. */
    private static final int THROWN = 200, SPARKS = 60;

    private StrikeRehearsal() {}

    /** Every frame with a world; does nothing once done, and waits for the ground under the eye. */
    public static void frame(ClientLevel level, FarView view) {
        if (spent >= ALL) return;
        Vec3 eye = view.camera();
        if (level.getChunkSource().getChunkNow(Mth.floor(eye.x) >> 4, Mth.floor(eye.z) >> 4) == null) return;
        long from = System.nanoTime(), now;
        do {
            long began = System.nanoTime();
            int n = turn++;
            step(n, level, view, eye);
            now = System.nanoTime();
            LONGEST[n % STEPS] = Math.max(LONGEST[n % STEPS], now - began);
        } while (now - from < FRAME);
        spent += now - from;
        if (spent < ALL) return;
        StringBuilder longest = new StringBuilder();
        for (int i = 0; i < STEPS; i++) longest.append(String.format(Locale.ROOT, " %s %.1f", NAMES[i], LONGEST[i] / 1e6));
        Incoming.LOG.info("A strike's landing rehearsed: {} steps, {} quads of trails, the longest, ms:{}", turn, laid, longest);
    }

    private static void step(int n, ClientLevel level, FarView view, Vec3 eye) {
        double a = 2.4 * n;
        Vec3 blast = eye.add(12 * Math.cos(a), 0, 12 * Math.sin(a));
        int small = Math.min(1 + n / STEPS, 24);       // the first ones are the slow ones
        switch (n % STEPS) {
            case 0 -> {
                FarRenderer.warm(view, 3 + small, n / STEPS, QUADS);
                laid += QUADS.size();
            }
            case 1 -> FragmentHits.rehearse(level, WeaponType.DRONE, blast, n);
            case 2 -> Fragments.rehearse(small, () -> {
                BlastSource s = BlastSource.of(WeaponType.DRONE, false);
                RandomSource random = RandomSource.create(n);
                if (n % (2 * STEPS) == 2) FrontLitter.spawn(level, blast, ChemicalFront.cached(s.chargeKg(), true), 2, 0, random);
                else NearLitter.spawn(level, s.chargeKg(), true, blast, eye, 0, random);
            });
            case 3 -> BlastSound.rehearse(level, eye, blast, BlastSounds.charge(BlastSource.of(WeaponType.DRONE, false)), n);
            default -> {
                // a paused game draws but does not tick: all of them would wait for the first tick
                if (thrown < THROWN && !Minecraft.getInstance().isPaused()) pieces(level, eye.add(3 * Math.cos(a), 1, 3 * Math.sin(a)), thrown++);
            }
        }
    }

    private static final BlockState[] OF = {Blocks.BRICKS.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(), Blocks.SHORT_GRASS.defaultBlockState()};

    /** One of each kind, thrown from {@code at} as a blast throws them. */
    private static void pieces(ClientLevel level, Vec3 at, int n) {
        ParticleEngine engine = Minecraft.getInstance().particleEngine;
        BlockState of = OF[n % OF.length];
        RandomSource random = RandomSource.create(n);
        Vec3 v = Explosions.dir(random, 0).scale(0.2 + random.nextDouble());
        BlastEffects.Clod clod = new BlastEffects.Clod(level, at, of, 60).unseen();
        clod.setParticleSpeed(v.x, v.y, v.z);
        engine.add(clod);
        Particle bit = engine.createParticle(new BlockParticleOption(ParticleTypes.BLOCK, of), at.x, at.y, at.z, 0, 0, 0);
        if (bit != null) {
            bit.scale(1e-5f).setLifetime(40);
            bit.setParticleSpeed(-v.x, v.y, -v.z);
        }
        // a spark only adds light: black adds none
        if (n < SPARKS) Fx.spark().vel(v).color(0, 0).life(30).gravity(0.04f).drag(0.96f).streak(n % 2).spent().spawn(level, at);
    }
}
