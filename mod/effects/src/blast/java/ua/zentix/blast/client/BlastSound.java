package ua.zentix.blast.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.base.api.Sightline;
import ua.zentix.base.api.Trace;
import ua.zentix.base.api.sound.BlastPulse;
import ua.zentix.base.api.sound.Exposure;
import ua.zentix.base.api.sound.Outdoor;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.scene.Scene;
import ua.zentix.scene.sound.BlastEchoes;
import ua.zentix.scene.sound.Ear;
import ua.zentix.scene.sound.Envelope;
import ua.zentix.scene.sound.Mix;
import ua.zentix.scene.sound.MixedShot;
import ua.zentix.scene.sound.OwnSources;
import ua.zentix.scene.sound.SoundFilters;
import ua.zentix.scene.sound.TerrainEcho;

/**
 * The sound of every explosion, as its wave comes to the ear. Nearer than {@link Outdoor#NEAR} m: one recording in the perspectives of its distance
 * with a low blow on the chest ({@link BlastMix}), the blow of the wave itself where the recording has lost it ({@link BlastPulse}), and the land's
 * echoes ({@link BlastEchoes}). Farther: the far perspective by the way over land ({@link Outdoor}). The seed picks the recording, so everyone hears the
 * same one and blasts differ. All of it goes into the one mix ({@link Ear}).
 */
public final class BlastSound {
    /** Only ever played here: the server names none of them. The perspectives of one recording have equal numbers of variants. */
    public static final SoundEvent NEAR = sound("near"), MID = sound("mid"), FAR = sound("far"), LOW = sound("low");
    /** The low blow has fewer variants, none of them tied to a perspective's. */
    private static final long LOW_SALT = 0x5DEECE66DL;
    /** When the wave of one kilogram is so many metres away, s: every charge's is the same, stretched by the root of its weight. */
    private static final float[] FRONT = Shock.arrival(4000, 1);

    private static String last = "";
    private static @Nullable BlastEchoes lastEchoes;

    private BlastSound() {}

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(Base.id("explosion." + name));
    }

    /** How long the wave of {@code works} kg takes to {@code metres}, s: near by it is faster than sound. */
    public static double arrival(double works, double metres) {
        if (!(works > 0)) return metres / Shock.SOUND;
        double w = Math.cbrt(works), z = Math.max(0, metres) / w;
        int i = (int) Math.min(z, FRONT.length - 2);
        double at = z >= FRONT.length - 1 ? FRONT[FRONT.length - 1] + (z - FRONT.length + 1) / Shock.SOUND : Mth.lerp(z - i, FRONT[i], FRONT[i + 1]);
        return w * at;
    }

    /** Echoes of a charge's wave, if our own sources still have room for them: to be told of the ear while the wave is on its way. */
    public static @Nullable BlastEchoes echoes(BlastMix.Charge c, Vec3 pos, long seed, OwnSources.Clock clock) {
        return BlastEchoes.sharing(clock, pos, wave(c), FAR, seed);
    }

    /**
     * What a landing asks the world for its sound, asked and thrown away: the open way to the ear, an echo's ray. A mod whose blasts must not cost the first frame calls
     * it a few times at world entry.
     */
    public static void rehearse(ClientLevel level, Vec3 ear, Vec3 at, BlastMix.Charge c, int ray) {
        SoundFilters.WORLD.open(ear, at);
        BlastEchoes.rehearse(level, ear, at, wave(c), ray);
    }

    private static TerrainEcho.Blast wave(BlastMix.Charge c) {
        return new TerrainEcho.Blast() {
            @Override
            public double arrivalTicks(double blocks) {
                return 20 * arrival(c.works(), blocks);
            }

            @Override
            public double pressure(double blocks) {
                return BlastMix.pressure(c, blocks);
            }
        };
    }

    /**
     * The wave is at the ear now, nearer than {@link Outdoor#NEAR}. Its own sounds are heard by the ear as it was before it, so call this before the harm it does.
     *
     * @param echoes of {@link #echoes}; null: none
     * @return how loud it comes, LUFS
     */
    public static double arrive(BlastMix.Charge c, Vec3 pos, long seed, OwnSources.Clock clock, @Nullable BlastEchoes echoes) {
        double tick = clock.ticks(0);
        Vec3 ear = ear();
        double d = ear.distanceTo(pos), pa = BlastMix.pressure(c, d), loudness = BlastMix.loudness(pa);
        BlastMix.Layers l = BlastMix.at(c, d);
        float pitch = BlastMix.pitch(c.kg());
        Ear.comes(loudness);
        List<MixedShot> shots = new ArrayList<>(4);
        SoundInstance loudest = null;
        float most = 0;
        float[] volumes = {l.near(), l.mid(), l.far()};
        SoundEvent[] events = {NEAR, MID, FAR};
        // into the mix before they play: the very first tick's volume already counts this blast
        Mix.Blast blast = Ear.blast();
        float open = open(ear, pos.add(0, 1.5, 0), c), gain = SoundFilters.blockedGain(open), highs = Ear.farAir(d) * SoundFilters.blockedHighs(open);
        for (int i = 0; i < 3; i++) {
            if (volumes[i] < Ear.AUDIBLE) continue;
            Mix.Layer layer = Ear.layer(events[i], volumes[i], pitch, seed, Mix.Kind.VIEW);
            blast.add(layer);
            MixedShot shot = Ear.shot(events[i], pos, volumes[i], pitch, seed, gain, highs, blast, layer);
            shots.add(shot);
            if (volumes[i] > most) {
                most = volumes[i];
                loudest = shot;
            }
        }
        if (l.sub() >= Ear.AUDIBLE) {
            // a recording of its own: adds to the perspectives by power
            Mix.Layer layer = Ear.layer(LOW, l.sub(), pitch, seed ^ LOW_SALT, Mix.Kind.APART);
            blast.add(layer);
            shots.add(Ear.shot(LOW, pos, l.sub(), pitch, seed ^ LOW_SALT, gain, highs, blast, layer));
        }
        // echoes and the blow wait for the moment the recording really starts: told of it before it plays
        if (echoes != null) {
            echoes.bus(blast);
            echoes.expect(tick, loudest);
        }
        Object owner = new Object();
        OwnSources.Anchor start = OwnSources.anchor(owner, loudest, clock, tick);
        if (loudest != null) Ear.late(blast, () -> Double.isNaN(start.zero()) ? Double.NaN : start.lateSeconds());
        boolean pulse = false;
        if (l.pulse() >= Ear.AUDIBLE) {
            short[] track = BlastPulse.render(pa, BlastMix.phase(c, d));
            float[] x = new float[track.length];
            for (int i = 0; i < x.length; i++) x[i] = track[i] / 32768f;
            pulse = OwnSources.play(owner, start, 0, Math.atan2(pos.z - ear.z, pos.x - ear.x), l.pulse(), track, BlastPulse.RATE, true, true, blast::lifted);
            if (pulse) {
                float[][] envelopes = Envelope.both(x, BlastPulse.RATE);
                blast.add(Mix.Layer.own(envelopes[0], envelopes[1], l.pulse(), 0));
            }
        }
        last = String.format(Locale.ROOT, "%.0f kg d %.0f p %.0f Pa (%.1f dB) phase %.1f ms loud %.1f LUFS pitch %.2f near %.2f mid %.2f far %.2f sub %.2f pulse %.2f %s echo %s",
                c.kg(), d, pa, 20 * Math.log10(Math.max(pa, 1e-9) / Exposure.REFERENCE_PA), 1000 * BlastMix.phase(c, d), loudness, pitch,
                l.near(), l.mid(), l.far(), l.sub(), l.pulse(), pulse ? "played" : "-", echoes == null ? "-" : "on");
        if (Trace.on()) Trace.write("blast.wave", pos, pa / 1000, loudness, "kPa, LUFS at the ear: %s", last);
        if (echoes != null) lastEchoes = echoes;
        Ear.play(blast, shots, pos, pitch, true);
        if (echoes != null) echoes.arrive(ear, BlastMix.uncapped(loudness - BlastMix.FAR_LUFS), pitch);
        return loudness;
    }

    /** So much rock or masonry on the straight way to the ear, blocks, and only what got away of the wave comes to it (est.). */
    private static final int THICK = 3;
    /** What the walls of a house do not stand, Pa: brick goes at 2 to 3 psi, boards sooner (Glasstone and Dolan 1977, table 5.145; est.). */
    private static final double WALLS = 20_000;

    /**
     * The open way to the ear. Walls it has broken muffle nothing, though the law may take them out of the world only after the wave has come by: a house with TNT in it was heard as through its whole walls, without its
     * crack.
     */
    private static float open(Vec3 ear, Vec3 at, BlastMix.Charge c) {
        float open = SoundFilters.open(ear, at);
        ClientLevel level = Minecraft.getInstance().level;
        if (open >= 1 || level == null) return open;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        double d = past((x, y, z) -> Destruction.stuff(level.getBlockState(p.set(x, y, z))), at, ear, c.works());
        return d > 0 ? SoundFilters.open(ear, at.lerp(ear, Math.min(1, d / ear.distanceTo(at)))) : open;
    }

    /** How far on its way {@code works} kg have broken every wall, m; 0: more stands there than walls. */
    static double past(Cells cells, Vec3 from, Vec3 to, double works) {
        double far = from.distanceTo(to), d = .25;
        int solid = 0;
        BlockPos was = null;
        for (; d < far && Shock.peak(d, works) > WALLS; d += .25) {
            BlockPos p = BlockPos.containing(from.lerp(to, d / far));
            if (p.equals(was)) continue;
            was = p;
            Stuff s = cells.at(p.getX(), p.getY(), p.getZ());
            if (s.solid() && (s.form() == Stuff.Form.FIRM || ++solid >= THICK)) return 0;
        }
        return d;
    }

    /** The wave is at the ear now, farther than {@link Outdoor#NEAR}, by {@code way}; what came of it. */
    public static Outdoor.Heard far(BlastMix.Charge c, Vec3 pos, Outdoor.Path way, long seed) {
        return far(FAR, BlastMix.v640(c), BlastMix.pitch(c.kg()), range(c), pos, way, seed);
    }

    /** How far off a charge is heard on a quiet night, m: as far as the server tells of it. */
    public static double range(BlastMix.Charge c) {
        return Exposure.reach(c.works());
    }

    /**
     * A blast far off with a recording of its own.
     *
     * @param v640 how loud it plays at {@link Outdoor#NEAR}
     * @param r0   how far off it is heard on a quiet night, m ({@link Exposure#audible})
     */
    public static Outdoor.Heard far(SoundEvent event, float v640, float pitch, double r0, Vec3 pos, Outdoor.Path way, long seed) {
        Outdoor.Heard heard = Outdoor.hear(r0, v640, way);
        float v = heard.volume();
        if (Trace.on()) Trace.write("blast.wave", pos, way.d(), v, "m, volume at the ear: from afar, %s", v < Ear.AUDIBLE ? "too faint to play" : event.getLocation());
        if (v < Ear.AUDIBLE) return heard;
        Mix.Blast blast = Ear.blast();
        Mix.Layer layer = Ear.layer(event, v, pitch, seed, Mix.Kind.APART);
        blast.add(layer);
        Ear.play(blast, List.of(Ear.shot(event, pos, v, pitch, seed, 1, highs(way), blast, layer)), pos, pitch, false);
        return heard;
    }

    /**
     * The way from a blast to the ear over land, in the weather of now; null: there is no world.
     *
     * @param d  how far, m
     * @param z  how much longer the way over what stands between is, m; 0: in sight ({@link Sightline})
     * @param hs of the blast over its ground, m
     * @param gs how porous that ground is, 0..1 ({@link #porous})
     */
    public static Outdoor.@Nullable Path way(double d, double z, double hs, double gs) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        Vec3 ear = ear();
        int x = Mth.floor(ear.x), zz = Mth.floor(ear.z), top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, zz);
        // by day the warm ground bends sound up and leaves a shadow, at night it does not
        return new Outdoor.Path(d, z, hs, Math.max(1.5, ear.y - top), gs, porous(level.getBlockState(new BlockPos(x, top - 1, zz))),
                level.dimensionType().hasSkyLight() ? Propagation.refraction(Air.of(level).stability()) : 0, level.getRainLevel(1), level.getThunderLevel(1));
    }

    /** What of the highs is left by that way and its air; 1 where the player's settings leave ways out. */
    public static float highs(Outdoor.Path way) {
        return SoundFilters.pathEffects() ? Outdoor.highs(way) * Ear.farAir(way.d()) : 1;
    }

    /** ISO 9613-2, 7.3.1: 1 is loose and swallows highs, 0 is hard and gives sound back. */
    public static double porous(BlockState ground) {
        if (!ground.getFluidState().isEmpty()) return 0;
        if (ground.is(Tags.Blocks.GRAVELS)) return .5;
        return ground.is(BlockTags.SNOW) || BlockFacts.of(ground).material() == Material.SOIL ? 1 : 0;
    }

    /** The last blast at the ear and its echoes, for logs; empty: none yet. */
    public static String describe() {
        return last.isEmpty() ? "" : last + (lastEchoes == null ? "" : "; " + lastEchoes.describe()) + "; " + Ear.describe();
    }

    /** Another place in time: what was on its way to the ear is not any more. */
    public static void reset() {
        last = "";
        lastEchoes = null;
        BlastClient.hush();
    }

    private static Vec3 ear() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    /** A blast on its way to the ear, wherever that goes meanwhile. */
    static final class Coming {
        /** Of a charge shut in rock the ground passes on so much, dull (est.): a thud nearby, no blow on the ears. */
        private static final double THUD = 1e-4;
        private final BlastMix.Charge charge;
        private final double out;
        private final Vec3 at;
        private final double high, ground;
        private final long seed;
        private final double late;
        private final OwnSources.Clock clock = Ear.clock();
        private final @Nullable BlastEchoes echoes;
        private boolean here;
        private @Nullable Vec3 was;

        /**
         * @param out  share of its wave that gets past what stands round it ({@link ua.zentix.blast.run.Shown.Seen#out})
         * @param late ticks since it went off
         */
        Coming(BlastMix.Charge charge, double out, Vec3 at, double high, double ground, double late, long seed) {
            this.charge = charge;
            this.late = late;
            this.out = out;
            this.at = at;
            this.high = high;
            this.ground = ground;
            this.seed = seed;
            echoes = late <= 0 && ear().distanceTo(at) < Outdoor.NEAR && open(at) ? echoes(charge, at, seed, clock) : null;
        }

        /** The land gives echoes to what goes off under the sky, not to a blast in a mine. */
        private static boolean open(Vec3 at) {
            ClientLevel level = Minecraft.getInstance().level;
            return level != null && level.getBrightness(LightLayer.SKY, BlockPos.containing(at.add(0, 1, 0))) > 0;
        }

        /** What walls let out of it, {@code least} at least: dull. */
        private BlastMix.Charge held(double least) {
            return out >= 1 ? charge : new BlastMix.Charge(charge.kg(), charge.works() * Math.max(out, least), Math.min(charge.crack(), .15));
        }

        /** Whether the blast and the ear are in places of their own, with thick walls or ground between. */
        private static boolean between(ClientLevel level, Vec3 at, Vec3 ear) {
            double d = at.distanceTo(ear);
            int solid = 0;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (double k = .5; k < d; k++) {
                Vec3 q = at.lerp(ear, k / d);
                if (level.getBlockState(p.set(q.x, q.y, q.z)).isSolidRender(level, p) && ++solid >= THICK) return true;
            }
            return false;
        }

        /** Once a client tick; true: there is nothing more to come. {@code wave} is told once how far off and how strong, Pa, it came. */
        boolean tick(ClientLevel level, java.util.function.DoubleConsumer wave) {
            if (here) {
                if (echoes != null) echoes.tick();
                return echoes == null || echoes.settled();
            }
            // the view is still that of the world left, or none: nobody is here yet
            Entity eye = Minecraft.getInstance().gameRenderer.getMainCamera().getEntity();
            if (eye == null || eye.level() != level) return false;
            Vec3 ear = ear();
            double d = ear.distanceTo(at);
            double since = clock.ticks(0) + late - 20 * arrival(charge.works(), d), moved = was == null ? late > 0 ? Double.POSITIVE_INFINITY : 0 : was.distanceTo(ear);
            was = ear;
            if (BlastMix.missed(since, moved)) {
                if (echoes != null) echoes.release();
                return true;
            }
            if (since < 0) {
                if (echoes != null) echoes.approach(ear);
                return false;
            }
            here = true;
            // over land only what came out into the open is heard
            BlastMix.Charge charge = d >= Outdoor.NEAR ? held(0) : out < 1 && between(level, at, ear) ? held(THUD) : this.charge;
            if (d < Outdoor.NEAR) arrive(charge, at, seed, clock, echoes);
            else {
                Outdoor.Path way = way(d, Sightline.trace(Scene.heights(level), at.x, at.y + 1, at.z, ear.x, ear.y, ear.z).pathDifference(), Math.max(1, high), ground);
                if (way != null && charge.works() > 0) far(charge, at, way, seed);
                if (echoes != null) echoes.release();
            }
            wave.accept(BlastMix.pressure(charge, Math.max(1, d)));
            return echoes == null || echoes.settled();
        }
    }
}
