package ua.zentix.incoming.client.nuclear;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Atmosphere;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.nuclear.moment.FlashLaw;
import ua.zentix.incoming.client.nuclear.moment.Moment;
import ua.zentix.incoming.client.nuclear.moment.Struck;
import ua.zentix.incoming.client.nuclear.moment.Weights;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.scene.sound.AmbientLoop;
import ua.zentix.scene.sound.Quarters;
import ua.zentix.scene.sound.SoundFilters;

/**
 * What is heard of a nuclear flash before its wave (presentation, not physical; the devices of the style CINEMA, each by its own switch): one track of a blow with the light,
 * stopped ears with a ring in them, and the hearing that comes back with the roar of the burning cloud, to its end. When is {@link NukeMoment#weights}, how loud that is {@link FlashLaw}; its
 * own swells are in the recordings ({@code tools/nuke_scene.py}). The wave comes at its own time with its own sounds ({@link NukeSounds}): a track that still sounds then draws back for
 * a breath, it alone, and the wave takes its place.
 * <p>
 * The deafness is the scene's, no injury: it enters what the world is heard with ({@link SoundFilters.Hearing}, set up by {@code ClientSounds}: the deeper of it and the hurt ear), is
 * never told to the server and never enters the dose of {@link Deafness}. All state is one player's: any number of flashes share the voices. Without a flash nothing runs.
 */
public final class FlashSounds {
    /** The ring at its highest, volume of its recording: far under everything, and heard for being the one steady tone. */
    static final float RING = 0.07f;
    /** Volume of the voices that tear off it: their file stands 20 dB over what is heard. */
    private static final float MELT = 0.1f;
    /** Volume of the track's recordings: between them their levels are in the files; so much under full that the wave, a far one too, is louder than the blow at the flash. */
    static final float TRACK = 0.8f;
    /** Ticks between rays that ask how open the ear is, and before a loop the engine refused is tried again. */
    private static final int LOOK = 4, RETRY = 20;
    /** The scene stands still after this many ticks without a step of its age. */
    private static final int STILL = 3;
    /** Ears that a near wave finds stopped let the world go over this share a tick after it. */
    private static final double RELEASE = 0.1;
    /** The ring goes on through the wave and dies by this factor a tick, where the hurt ear has no louder one; faster where a scene has its own. */
    private static final float RING_DIES = 0.98f, RING_YIELDS = 0.87f;
    /** The game's music stays away for this long after the last scene, ticks: until the ears have come back to themselves; no fixed time, for the game starts a track at the end of it. */
    private static final int UNTIL_MUSIC = 20 * 150, UNTIL_MUSIC_MOST = 20 * 300;
    /** Light at the eye from which the music breaks off. */
    private static final double STARTLED = 0.2;

    private static final FlashLaw.Blows BLOWS = new FlashLaw.Blows();
    /** Flashes whose blow has been, with the light it came with. */
    private static final Map<Integer, Double> STRUCK = new HashMap<>();
    /** Blows that found no channel free, with their volume: tried again every frame while they are not late. */
    private static final Map<Integer, Double> WAITING = new HashMap<>();
    private static final List<Shot> SHOTS = new ArrayList<>();
    /** The stopped ears, a take for either ear. */
    private static final Loop[] HUM = {new Loop(() -> new Head(ModSounds.NUKE_HUM.get(), SoundSource.AMBIENT, 0)), new Loop(() -> new Head(ModSounds.NUKE_HUM.get(), SoundSource.AMBIENT, 1))};
    private static final Loop TONE = new Loop(() -> new Head(ModSounds.NUKE_TINNITUS.get(), SoundSource.MASTER, 0));
    /** Flashes whose return of hearing has been, begun or not. */
    private static final Set<Integer> ROARED = new HashSet<>(), MELTED = new HashSet<>();
    /** What comes back and roars now, to either side of the cloud's middle, so that it fills its part of the sky; empty: nothing. */
    private static final List<Sky> SKY = new ArrayList<>();
    /** Half the angle between two sides, rad. */
    private static final double WIDE = Math.toRadians(70);

    /** Sounds of the real wave: deafness does not stand before them. Weak keys; read on the sound thread too. */
    private static final Map<SoundInstance, Boolean> WAVE = Collections.synchronizedMap(new WeakHashMap<>());
    /** What the world is heard with now; exactly 1 outside the scene. */
    private static volatile float gain = 1, highs = 1;
    private static boolean running;
    private static float ring;
    private static double present, clock = Double.NaN, stopped, breath = 1, held = 1, shelter = Double.NaN, wanted = 1, power, rung, reveal = Double.NaN;
    /** The detonation the track is of, and the last pitch of its ring. */
    private static int of = -1;
    private static float pitch = 1;
    private static int look, still, music, waits;

    private FlashSounds() {}

    /** Client tick, after the detonations' own sounds and {@link Deafness}. */
    static void tick() {
        if (music > 0) music--;
        List<Moment> all = NukeMoment.all();
        if (all.isEmpty() && !running) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        running = true;
        Weights w = NukeMoment.weights();
        Moment lead = scene(all);
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        BLOWS.tick();
        // by the detonations' clock, which a tick moves: the moment's own age moves by frames, and those may take many ticks
        double shown = 0;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) shown += a.ticks(0);
        still = shown == clock ? still + 1 : 0;
        clock = shown;
        // a held or paused show falls silent; a tick or two without a step is only the clock's
        boolean goes = lead != null && still <= STILL;
        if (goes && lead.felt() >= STARTLED && !lead.met() && IncomingConfig.CLIENT.atmosphere.get() != Atmosphere.SOFT) music = Math.max(music, UNTIL_MUSIC + (int) (Math.floorMod(lead.id() * 0x9E3779B9L, 1000) / 1000.0 * (UNTIL_MUSIC_MOST - UNTIL_MUSIC)));
        if (lead != null) shelter(ear, lead.ball());
        double drawn = 1;
        for (Moment m : all) {
            boolean own = m.id() == (lead != null ? lead.id() : of);
            // a wave nobody hears ends nothing
            if (!own && !strong(m.id(), ear)) continue;
            if (m.met() || m.untilWave() < 0) {
                // it has come (in a replay sought behind the flash without a sound): the track is over, under the blow
                if (m.untilWave() > -0.5) {
                    for (Shot s : SHOTS) if (s.until == m.id()) s.cut(2);
                    for (Sky s : SKY) s.cut(2);
                }
            } else drawn = Math.min(drawn, FlashLaw.breath(m.untilWave(), m.age() + m.untilWave()));
        }
        breath = drawn;
        ears(mc, w, lead, goes);
        // the edge where a wave leaves no time to melt may pass over a player who moves
        held += Math.clamp(held(lead) - held, -0.1, 0.1);
        roar(ear, lead, goes);
        SHOTS.removeIf(s -> s.done(mc));
        if (ClientNuclear.DIAG && mc.level.getGameTime() % 10 == 0) Incoming.LOG.info("flashSounds,{}", describe());
        // its wave has passed and all has died away: nothing runs until the next
        if (all.isEmpty() && gain == 1 && highs == 1 && ring == 0 && SHOTS.isEmpty() && SKY.isEmpty()) reset();
    }

    /** The flash the track is of ({@link FlashLaw#scene}). */
    @Nullable
    private static Moment scene(List<Moment> all) {
        FlashLaw.Seen now = FlashLaw.scene(NukeMoment.seen());
        for (Moment m : all) if (now != null && m.id() == now.id()) return m;
        return null;
    }

    /** Whether the wave of detonation {@code id} strikes at this ear, or only rolls by. */
    private static boolean strong(int id, Vec3 ear) {
        for (ClientNuclear.Active a : ClientNuclear.detonations()) if (a.d.id() == id) return a.d.psi(ear) >= FrontLaw.DULL_PSI;
        return false;
    }

    /** The blow of each flash that has just struck the ears ({@link Moment#ears}): with the frame that shows its white, not a tick later ({@link NukeMoment#frame}). */
    static void frame() {
        Weights w = NukeMoment.weights();
        List<Moment> all = NukeMoment.all();
        for (Moment m : all) {
            Double waits = WAITING.get(m.id());
            if (waits != null) strike(m, waits);
            if (m.ears() <= STRUCK.getOrDefault(m.id(), 0.0) || m.age() > Struck.BLOW_LATEST || !IncomingConfig.CLIENT.flashStrike.get()) continue;
            running = true;
            STRUCK.put(m.id(), m.ears());
            shelter(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), m.ball());
            double gap = Double.POSITIVE_INFINITY;
            for (Moment o : all) if (o.age() > m.age()) gap = Math.min(gap, o.age() - m.age());
            double v = BLOWS.admit(FlashLaw.blow(w.ears(), m.ears(), gap) * FlashLaw.before(m.age() + m.untilWave()));
            if (v > 0) strike(m, v);
            else NukeMoment.log(m.id()).noBlow(FlashLaw.before(m.age() + m.untilWave()) < .1 ? "the wave is the blow" : "one with another flash");
        }
    }

    /** The blow itself. Among hundreds of other sounds there may be no channel for it: the least of them gives way, and it comes a frame or two later, or not at all, and then nothing rings either. */
    private static void strike(Moment m, double v) {
        if (m.age() > Struck.BLOW_LATEST) {
            WAITING.remove(m.id());
            NukeMoment.unstruck(m.id());
            NukeMoment.log(m.id()).noBlow("no channel free");
            return;
        }
        // felt through walls too, duller
        float volume = (float) (TRACK * v * (0.6 + 0.4 * shelter)), highs = (float) (0.15 + 0.85 * shelter);
        int had = SHOTS.size();
        boolean begun = false;
        for (int side = 0; side < 2; side++) begun |= shot(m, side, volume, highs, FlashLaw.yields(m.age() + m.untilWave()));
        if (begun) {
            WAITING.remove(m.id());
            if (SHOTS.size() == had) NukeMoment.log(m.id()).noBlow("muted");
            else NukeMoment.log(m.id()).blow(m.age(), volume);
        } else {
            WAITING.put(m.id(), v);
            room();
        }
    }

    /** Two channels for the blow: the faintest of the world's sounds that play once end. What has ended by itself is still listed for a second and holds no channel; a stream has channels of its own. */
    private static void room() {
        SoundEngine engine = Minecraft.getInstance().getSoundManager().soundEngine;
        engine.instanceToChannel.entrySet().stream().filter(e -> !e.getValue().isStopped()).map(Map.Entry::getKey).filter(s -> !s.isLooping() && !s.getSound().shouldStream() && !own(s) && !(s instanceof Sky) && !WAVE.containsKey(s))
                .sorted(Comparator.comparingDouble(FlashSounds::heard)).limit(2).toList().forEach(engine::stop);
    }

    /** How loud {@code s} is at the ear, about. */
    private static double heard(SoundInstance s) {
        if (s.getAttenuation() == SoundInstance.Attenuation.NONE || s.isRelative()) return s.getVolume();
        return s.getVolume() / (1 + Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(new Vec3(s.getX(), s.getY(), s.getZ())) / 16);
    }

    /** Stopped ears: what is left of the world, the blood in them and the ring. */
    private static void ears(Minecraft mc, Weights w, @Nullable Moment lead, boolean goes) {
        // while the show stands still ({@code /tick freeze}) the world is heard again: it would seem broken
        present = Math.clamp(goes ? present + 0.34 : present - 0.1, 0, 1);
        double cut = present * w.cutOff();
        // a wave that finds the ears stopped does not open them a moment before it
        boolean near = goes && lead != null && lead.untilWave() < 0.8;
        stopped = near ? Math.max(cut, stopped) : Math.max(cut, stopped - RELEASE);
        if (!near && lead != null) stopped = cut;
        float g = FlashLaw.gain(stopped), h = FlashLaw.highs(stopped);
        boolean was = gain < 1 || highs < 1;
        gain = g;
        highs = h;
        if (was || g < 1 || h < 1) playing(mc);
        if (was && g == 1 && h == 1) SoundFilters.restoreLoops();
        double hum = goes && lead != null ? TRACK * Math.sqrt(near ? stopped : cut) * FlashLaw.hum(lead.age()) * breath * held : 0;
        for (int side = 0; side < 2; side++) HUM[side].play(Vec3.ZERO, new Vec3(side == 0 ? -3 : 3, 0, 0), hum, 1, 1);
        float own = 0;
        if (goes && lead != null) {
            Weights its = NukeMoment.alone(lead.id());
            if (lead.id() != of) power = rung = 0;
            of = lead.id();
            if (its != null) {
                // whole to the end: the clock lets go of it just before the wave, the ring does not
                power = Math.max(power, its.power());
                // no ring louder than the blow that left it
                rung = Math.max(rung, its.ears());
                reveal = its.reveal();
            }
            double wave = lead.age() + lead.untilWave(), returns = FlashLaw.returns(reveal, wave);
            if (rings())
                own = (float) (RING * rung * FlashLaw.ring(lead.age()) * FlashLaw.ringLeft(lead.age(), returns, wave));
            // it slides down once and stays there, whatever comes after its scene; a louder ring that sounds already is not bent
            if (Math.max(ring, Deafness.ringing()) < 0.01f || own >= 0.9f * ring) pitch = (float) (FlashLaw.ringPitch(lead.age()) * FlashLaw.ringBends(lead.age(), returns));
        }
        // one ring in the head, the louder: while this one sounds it is the one of the blast that hurts the ear too
        float dies = ring * (lead == null ? RING_DIES : RING_YIELDS);
        if (dies < 0.001f || !IncomingConfig.CLIENT.nukeTinnitus.get()) dies = 0;
        ring = own > 0 || dies > 0 ? Math.max(Math.max(own, dies), Deafness.ringing()) : 0;
        TONE.play(Vec3.ZERO, Vec3.ZERO, ring, 1, pitch);
    }

    /** Whether ears stopped by a flash ring: the scene's own ring, no hurt. */
    private static boolean rings() { return IncomingConfig.CLIENT.nukeTinnitus.get() && IncomingConfig.CLIENT.flashDeafness.get(); }

    /** The stillness holds back before a ring that melts. */
    private static double held(@Nullable Moment lead) {
        return lead == null || !rings() ? 1 : FlashLaw.holds(lead.age(), FlashLaw.returns(reveal, lead.age() + lead.untilWave()), lead.age() + lead.untilWave());
    }

    /** Hearing comes back, and what it finds is the cloud's roar: once for a flash, and one at a time. */
    private static void roar(Vec3 ear, @Nullable Moment lead, boolean goes) {
        boolean on = IncomingConfig.CLIENT.mushroomRoar.get();
        if (goes && lead != null && rings() && !MELTED.contains(lead.id())) {
            double wave = lead.age() + lead.untilWave(), back = FlashLaw.returns(reveal, wave), from = FlashLaw.melts(back);
            if (lead.age() >= from) {
                MELTED.add(lead.id());
                float v = (float) (MELT * rung * FlashLaw.leisure(back, wave));
                if (lead.age() < from + FlashLaw.LATE && v > 0.002f) {
                    for (Sky s : SKY) if (s instanceof Melt) s.cut(20);
                    Melt left = new Melt(lead.id(), 0, v), right = new Melt(lead.id(), 1, v);
                    if (begins(left) && !begins(right)) left.cut(1);
                }
            }
        }
        if (goes && lead != null && on && !ROARED.contains(lead.id())) {
            double from = FlashLaw.returns(reveal, lead.age() + lead.untilWave());
            if (lead.age() >= from) {
                ROARED.add(lead.id());
                // a first cloud that has only begun to roar goes on; joined in the middle of a show there is nothing to begin
                boolean goesOn = SKY.stream().anyMatch(s -> !(s instanceof Melt) && s.step == 0 && s.heard < FlashLaw.ROARS);
                if (lead.age() < from + FlashLaw.LATE && !goesOn && power > 0.02) {
                    for (Sky s : SKY) if (!(s instanceof Melt)) s.cut(20);
                    Sky left = new Sky(lead.id(), 0, (float) (TRACK * power)), right = new Sky(lead.id(), 1, (float) (TRACK * power));
                    // from one side alone it would be no sky
                    boolean begun = begins(left);
                    if (begun && !begins(right)) left.cut(1);
                    else if (begun) NukeMoment.log(lead.id()).roar(lead.age());
                }
            }
        }
        // stopped with the show, or its scene gone without a wave: a recording cannot wait
        waits = goes || SKY.isEmpty() ? 0 : waits + 1;
        if (waits > 20) for (Sky s : SKY) s.cut(3);
        if (SKY.isEmpty()) return;
        for (Sky s : SKY) if (ClientNuclear.detonations().stream().noneMatch(a -> a.d.id() == s.of && !a.discarded)) s.cut(5);
        double loud = 0;
        Vec3 from = Vec3.ZERO;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            Detonation d = a.d;
            MushroomModel.Shape s = MushroomModel.shape(a.airSeconds(0), d.yieldKt(), d.hobMetres(), d.surface());
            if (s == null || a.discarded) continue;
            Vec3 way = d.burst().subtract(ear);
            double v = FlashLaw.looms(d.blocks(s.capR()), d.blocks(s.top()), Math.hypot(way.x, way.z));
            loud = Math.max(loud, v);
            from = from.add(new Vec3(way.x, d.groundY() + d.blocks(s.capY()) - ear.y, way.z).normalize().scale(v * v));
        }
        Vec3 way = from.lengthSqr() < 1e-9 ? new Vec3(0, 1, 0) : from.normalize();
        for (Sky s : SKY) s.lead(ear, way, !goes || !(s instanceof Melt ? rings() : on) ? 0 : present * breath * (s instanceof Melt ? 1 : loud));
        Minecraft mc = Minecraft.getInstance();
        SKY.removeIf(s -> s.done(mc));
    }

    /** Under the open sky the scene is the one of open ground, beside a house too: only who is inside hears it duller. */
    private static double outdoors(Vec3 ear) {
        return FlashLight.finds(0, Minecraft.getInstance().level.getBrightness(LightLayer.SKY, BlockPos.containing(ear)));
    }

    /** How open the ear is toward the {@code ball}: walls round it, by rays. */
    private static void shelter(Vec3 ear, Vec3 ball) {
        if (look-- <= 0) {
            look = LOOK;
            wanted = SoundFilters.pathEffects() ? Math.max(outdoors(ear), SoundFilters.openRays(ear, Math.atan2(ball.z - ear.z, ball.x - ear.x))) : 1;
        }
        shelter = Double.isNaN(shelter) ? wanted : shelter + Math.clamp(wanted - shelter, -0.05, 0.05);
    }

    /**
     * Our own sounds that play once keep the filter they started with ({@link SoundFilters#loops} follows all others): while the ears close and open they are
     * followed here, or a long one would stay clear, or dull to its end.
     */
    private static void playing(Minecraft mc) {
        for (SoundInstance s : mc.getSoundManager().soundEngine.instanceToChannel.keySet()) {
            if (!s.isLooping() && !own(s) && s instanceof SoundFilters.Muffled m) SoundFilters.update(s, m.lowpassGain(), m.lowpassHighs());
        }
    }

    // ---------------------------------------------------------------- the game's music

    /** The game's music breaks off at the flash and stays away until the scene is long over; records in a jukebox play on. */
    public static void music(SelectMusicEvent e) {
        if (music > 0 && IncomingConfig.CLIENT.atmosphere.get() != Atmosphere.SOFT) e.overrideMusic(null);
    }

    // ---------------------------------------------------------------- what the world is heard with

    /** Volume left of {@code sound} by the scene; exactly 1 outside it. Called from the sound thread too. */
    public static float gain(SoundInstance sound) {
        float g = gain;
        return g == 1 || clear(sound) ? 1 : g;
    }

    /** Highs left of it. */
    public static float highs(SoundInstance sound) {
        float h = highs;
        return h == 1 || clear(sound) ? 1 : h;
    }

    /** The same for a source of our own. */
    public static float gain() { return gain; }

    public static float highs() { return highs; }

    /** {@code sound} is the real wave's, coming now: whole, whatever the scene has left of the world. */
    static void whole(SoundInstance sound) {
        WAVE.put(sound, true);
    }

    /** Sounds in the head: neither deafness nor hurt ears nor the dust round the head stand before them. */
    public static boolean own(SoundInstance sound) { return sound instanceof Inner; }

    /** Music and records, as {@link Deafness} leaves them. */
    private static boolean apart(SoundInstance sound) { return sound.getSource() == SoundSource.MUSIC || sound.getSource() == SoundSource.RECORDS; }

    /** The roar comes as the ears open: that is in its recording. */
    private static boolean clear(SoundInstance sound) { return own(sound) || apart(sound) || sound instanceof Sky || WAVE.containsKey(sound); }

    /** The ring sounding here now, a volume: {@link Deafness} leaves its own to it. */
    static float ringing() { return ring; }

    // ---------------------------------------------------------------- end

    /** Silence at once: the world left, death, another dimension, a replay's seek. */
    static void reset() {
        if (!running) return;
        boolean was = gain < 1 || highs < 1;
        gain = highs = 1;
        if (was) SoundFilters.restoreLoops();
        if (was && Minecraft.getInstance().level != null) playing(Minecraft.getInstance());
        running = false;
        ring = 0;
        stopped = 0;
        breath = held = 1;
        shelter = Double.NaN;
        wanted = 1;
        clock = reveal = Double.NaN;
        power = rung = 0;
        of = -1;
        pitch = 1;
        waits = 0;
        present = 0;
        still = look = 0;
        BLOWS.clear();
        STRUCK.clear();
        WAITING.clear();
        ROARED.clear();
        MELTED.clear();
        for (Loop l : HUM) l.stop();
        TONE.stop();
        for (Sky s : SKY) s.cut(3);
        SKY.clear();
        for (Shot s : SHOTS) s.cut(3);
        SHOTS.clear();
    }

    /** The world is left: its music is another's. */
    static void leave() {
        reset();
        music = 0;
        WAVE.clear();
    }

    static String describe() {
        Sky roar = null, melt = null;
        for (Sky v : SKY) if (v instanceof Melt) melt = v; else roar = v;
        return String.format(Locale.ROOT, "gain %.3f highs %.3f hum %.2f ring %.3f pitch %.3f melt %.2f roar %.2f at %.1f breath %.2f held %.2f shelter %.2f shots %d music %d", gain, highs, HUM[0].volume(), ring, pitch,
                melt == null ? 0 : melt.getVolume(), roar == null ? 0 : roar.getVolume(), roar == null ? 0 : roar.heard, breath, held, shelter, SHOTS.size(), music);
    }

    // ---------------------------------------------------------------- voices

    /** Sounds the listener's mind always hears. */
    private interface Inner {}

    /** One loop of the scene, whatever the number of flashes: started when it has something to say, let go when it has not. */
    private static final class Loop {
        private final Supplier<AmbientLoop> made;
        @Nullable
        private AmbientLoop sound;
        private int wait;

        Loop(Supplier<AmbientLoop> made) { this.made = made; }

        void play(Vec3 ear, Vec3 toward, double volume, float highs, float pitch) {
            Minecraft mc = Minecraft.getInstance();
            if (wait > 0) wait--;
            if (sound != null && !sound.playing()) {
                forget(mc, sound);
                sound = null;
            }
            if (volume <= 0.0005) {
                stop();
                return;
            }
            if (sound == null) {
                AmbientLoop fresh = made.get();
                if (wait > 0 || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0 || mc.options.getSoundSourceVolume(fresh.getSource()) <= 0) return;
                fresh.set(ear, toward, (float) volume, highs, pitch);
                mc.getSoundManager().play(fresh);
                wait = RETRY;
                sound = fresh;
                return;
            }
            sound.set(ear, toward, (float) volume, highs, pitch);
        }

        void stop() {
            if (sound != null) sound.end();
            sound = null;
        }

        float volume() { return sound == null ? 0 : sound.getVolume(); }
    }

    /** A loop in the head: at the listener, whatever the way it looks and moves. */
    private static final class Head extends AmbientLoop implements Inner {
        Head(SoundEvent event, SoundSource source, int take) {
            super(event, source, 1, Quarters.seed(2, take));
            relative = true;
        }
    }

    /** What comes back, from one side of the cloud: plays once, its swells and its end are its own. */
    private static class Sky extends AbstractTickableSoundInstance implements SoundFilters.Muffled {
        /** The detonation it is of. */
        private final int of;
        private final int side;
        private final float power;
        /** Seconds of it heard. */
        private double heard;
        private float step, open = 1;

        Sky(int of, int side, float power) { this(ModSounds.NUKE_ROAR.get(), of, side, power); }

        Sky(SoundEvent event, int of, int side, float power) {
            super(event, SoundSource.AMBIENT, RandomSource.create(Quarters.seed(2, side)));
            this.of = of;
            this.side = side;
            this.power = power;
            attenuation = Attenuation.NONE;
            volume = 0.001f;
        }

        boolean going() { return step > 0; }

        float level() { return power; }

        /** {@code loud}: by the cloud's size in the sky and the breath. */
        void lead(Vec3 ear, Vec3 way, double loud) {
            Vec3 at = ear.add(way.yRot((float) (side == 0 ? WIDE : -WIDE)).scale(3));
            x = at.x;
            y = at.y;
            z = at.z;
            open = (float) shelter;
            // a voice that goes keeps what it had
            if (step > 0) return;
            double to = power * loud * SoundFilters.blockedGain(open);
            volume = (float) (loud < 0.9 ? to : volume + Math.clamp(to - volume, -0.1, 0.1));
        }

        /** Fade over this many ticks. */
        void cut(int ticks) {
            if (step == 0) step = Math.max(volume, 0.001f) / ticks;
        }

        @Override
        public void tick() {
            heard += Minecraft.getInstance().getTickTargetMillis(50) / 1000.0;
            volume = Math.max(0, volume - step);
            if (step > 0 && volume <= 0) stop();
            else SoundFilters.update(this, lowpassGain(), lowpassHighs());
        }

        boolean done(Minecraft mc) {
            if (!isStopped() && mc.getSoundManager().soundEngine.instanceToChannel.containsKey(this)) return false;
            forget(mc, this);
            return true;
        }

        @Override
        public boolean canStartSilent() { return true; }

        @Override
        public float lowpassGain() { return 1; }

        @Override
        public float lowpassHighs() { return SoundFilters.blockedHighs(open); }
    }

    /** The voices that tear off the ring: in the head, one ear each, whatever the ear is turned to. */
    private static final class Melt extends Sky implements Inner {
        Melt(int of, int side, float power) {
            super(ModSounds.NUKE_MELT.get(), of, side, power);
            relative = true;
            x = side == 0 ? -3 : 3;
        }

        @Override
        void lead(Vec3 ear, Vec3 way, double loud) { if (!going()) volume = (float) (level() * loud); }

        @Override
        public float lowpassHighs() { return 1; }
    }

    /** Whether {@code s} has begun: a slider at zero or no channel free leaves it out. */
    private static boolean begins(Sky s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.getSoundSourceVolume(SoundSource.AMBIENT) <= 0 || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0) return false;
        mc.getSoundManager().play(s);
        return mc.getSoundManager().soundEngine.instanceToChannel.containsKey(s) && SKY.add(s);
    }

    /** A slider at zero took the sound's channel: the engine goes on ticking it, silent, until it is taken out by hand. */
    private static void forget(Minecraft mc, SoundInstance sound) { mc.getSoundManager().soundEngine.tickingSounds.remove(sound); }

    /** Whether it sounds, or nobody wants to hear it; false: the engine had no channel. */
    private static boolean shot(Moment m, int side, float volume, float highs, boolean yields) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.getSoundSourceVolume(SoundSource.AMBIENT) <= 0 || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0) return true;
        Shot s = new Shot(m.id(), m.ball(), side, volume, highs, yields ? m.id() : -1);
        mc.getSoundManager().play(s);
        // no channel free: the engine has dropped it
        return mc.getSoundManager().soundEngine.instanceToChannel.containsKey(s) && SHOTS.add(s);
    }

    /** The blow: once, one side of the head; ends early, never as if cut, when its switch goes off or the wave takes its place. */
    private static final class Shot extends AbstractTickableSoundInstance implements SoundFilters.Muffled, Inner {
        private final Vec3 ball;
        private final int side;
        private final float highs;
        /** Its detonation, and the one whose wave ends it; -1: none. */
        private final int id, until;
        private float whole, step;

        Shot(int id, Vec3 ball, int side, float volume, float highs, int until) {
            super(ModSounds.NUKE_STRIKE.get(), SoundSource.AMBIENT, RandomSource.create(Quarters.seed(2, side)));
            this.ball = ball;
            this.side = side;
            this.volume = whole = volume;
            this.highs = highs;
            this.id = id;
            this.until = until;
            attenuation = Attenuation.NONE;
            place();
        }

        private void place() {
            Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), way = ball.subtract(ear).normalize();
            // felt in the whole head, from the ball's side
            Vec3 at = ear.add(new Vec3(way.x, 0, way.z).normalize().yRot((float) (side == 0 ? WIDE : -WIDE)).scale(3));
            x = at.x;
            y = at.y;
            z = at.z;
        }

        /** Fade over this many ticks. */
        void cut(int ticks) {
            if (step > 0) return;
            // from where the breath has it
            whole = volume;
            step = Math.max(whole, 0.001f) / ticks;
        }

        @Override
        public void tick() {
            place();
            if (!IncomingConfig.CLIENT.flashStrike.get()) cut(3);
            whole = Math.max(0, whole - step);
            volume = (float) (step > 0 ? whole : whole * breath * (id == of ? held : 1));
            if (step > 0 && whole <= 0) stop();
        }

        boolean done(Minecraft mc) {
            if (!isStopped() && mc.getSoundManager().soundEngine.instanceToChannel.containsKey(this)) return false;
            forget(mc, this);
            return true;
        }

        @Override
        public float lowpassGain() { return 1; }

        @Override
        public float lowpassHighs() { return highs; }
    }
}
