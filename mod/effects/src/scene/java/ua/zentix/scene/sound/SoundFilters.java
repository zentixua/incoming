package ua.zentix.scene.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTEfx;
import org.lwjgl.openal.EXTSourceRadius;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.sound.Air;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * OpenAL EFX low-pass for our sounds: air along the path “absorbs” highs (farther means more muffled), a hill or
 * house between source and ear muffles further, and after a nearby shock wave everything is muffled (deafness, {@link Hearing}: also what a mod
 * puts round the ear, like thick dust).
 * <p>
 * Filtered sound implements {@link Muffled}: one-shots get a filter at start ({@link PlaySoundSourceEvent}),
 * projectile engine each tick ({@link #update}). All OpenAL access runs on sound thread with current context;
 * binding copies filter parameters to source, so one filter object serves all.
 * Our sound paths remain ours with Sound Physics Remastered: each sound plays 3 blocks from ear toward source
 * (or at its retarded audible position); our model computes path volume and highs, whereas it would see only
 * these 3 blocks — distant impact would sound near. So our direct filter replaces its filter ({@link #direct});
 * its rate of every sound of ours is 0 ({@link SoundPhysicsRates}), preventing its reflections over our echoes. Our filter overwrites its new playing-sound evaluations
 * ({@code update_moving_sounds}) every tick ({@link #OWN}). Other sounds use its path: our hearing's filter
 * multiplies its filter ({@link Spr}); OpenAL source has one direct filter, and ours would otherwise remove
 * barriers from every sound for the pall's minutes.
 */
public final class SoundFilters {
    /** Frequency where EFX measures highs, Hz: air high attenuation is ISO 9613-1 at this frequency ({@link Air}). */
    private static final double HIGHS_HZ = 5000;

    /** OpenAL filter ID (created on sound thread on first need), −1 — no EFX. */
    private static volatile int filter;
    private static Boolean soundPhysics;
    /**
     * Sound Physics Remastered filter at the start of others' loops (water, beacon, mod loops): while hearing is
     * hurt we set their filter each tick ({@link #loops}), taking its share from here. Sound thread only;
     * weak keys — forget sound, entry goes away.
     */
    private static final Map<SoundInstance, float[]> SPR_AT_START = new WeakHashMap<>();
    /**
     * Our filter on our sounds while Sound Physics is present: its {@code update_moving_sounds} re-evaluates each
     * playing sound every few ticks, setting its own filter and air absorption even with a 0 entry in
     * {@code sound_rates}; {@link #loops} restores ours each tick after it. Sound thread only; weak keys.
     */
    private static final Map<SoundInstance, float[]> OWN = new WeakHashMap<>();
    /**
     * Others' loops (ambient water and Nether, beacon, minecart, mod loops) currently carrying our filter, and its
     * values: managed by {@link #loops}. Client thread only; weak keys.
     */
    private static final Map<SoundInstance, float[]> LOOPS = new WeakHashMap<>();
    /**
     * Loop filter does not change below this (OpenAL calls per loop per tick are unnecessary). Only without
     * Sound Physics: its {@code update_moving_sounds} replaces our loop filter every few ticks, so ours is needed
     * every tick (with ruptured eardrums it stays unchanged for game weeks).
     */
    private static final float LOOP_STEP = 0.005f;
    /**
     * Hearing returned at once (death, replay rewind, setting): restore filters to all others' loops, including
     * those started during deafness since last {@link #loops} and not yet in {@link #LOOPS}. Client thread only.
     */
    private static boolean restoreAll;

    private static final Logger LOG = LogUtils.getLogger();

    /** What lies between any sound and the player's mind: hurt ears, dust round the head. Read on the sound thread too. */
    public interface Hearing {
        /** Whether air and walls on the way muffle (a player's setting). */
        default boolean path() {
            return true;
        }

        /** Volume and highs left of {@code sound}, 0..1; 1: heard as it is. */
        float gain(SoundInstance sound);

        float highs(SoundInstance sound);

        /** {@code sound} is the wave's own: heard by the ear as it was before the wave. */
        default void before(SoundInstance sound) {}

        /** What is left of the volume of a sound that is no {@link SoundInstance} ({@link OwnSources}); {@code before}: of the wave's own, coming in this tick. */
        default float gain(boolean before) {
            return 1;
        }

        default float highs(boolean before) {
            return 1;
        }
    }

    private static final Hearing WHOLE = new Hearing() {
        @Override
        public float gain(SoundInstance sound) {
            return 1;
        }

        @Override
        public float highs(SoundInstance sound) {
            return 1;
        }
    };
    /** The scene's own (what the parts did to the ear), and that of a mod. */
    private static volatile Hearing simple = WHOLE, law = WHOLE;
    /** Both at once: each knows only its own waves. */
    private static final Hearing BOTH = new Hearing() {
        @Override
        public boolean path() {
            return law.path();
        }

        @Override
        public float gain(SoundInstance sound) {
            return simple.gain(sound) * law.gain(sound);
        }

        @Override
        public float highs(SoundInstance sound) {
            return simple.highs(sound) * law.highs(sound);
        }

        @Override
        public void before(SoundInstance sound) {
            simple.before(sound);
            law.before(sound);
        }

        @Override
        public float gain(boolean before) {
            return simple.gain(before) * law.gain(before);
        }

        @Override
        public float highs(boolean before) {
            return simple.highs(before) * law.highs(before);
        }
    };

    /** A mod with its own law of hearing. At setup. */
    public static void hearing(Hearing law) {
        SoundFilters.law = law;
    }

    public static void simple(Hearing own) {
        simple = own;
    }

    static void before(SoundInstance sound) {
        BOTH.before(sound);
    }

    private SoundFilters() {}

    private static long wetAt = Long.MIN_VALUE;
    private static double wet;

    /** Of the air near the ground, once a tick. */
    private static double humidity() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return Air.HUMIDITY;
        if (level.getGameTime() != wetAt) {
            wetAt = level.getGameTime();
            wet = ua.zentix.base.api.Air.of(level).surfaceHumidity();
        }
        return wet;
    }

    /** Sound needing a filter: overall gain and high fraction (0..1). */
    public interface Muffled {
        float lowpassGain();

        float lowpassHighs();

        /** What its law asks for now, for a recording ({@link SoundTrace}). */
        default String law() {
            return "";
        }
    }

    static float hearingOf(SoundInstance sound) {
        return BOTH.gain(sound);
    }

    static float highsOf(SoundInstance sound) {
        return BOTH.highs(sound);
    }

    static float hearing(boolean before) {
        return BOTH.gain(before);
    }

    static float hearingHighs(boolean before) {
        return BOTH.highs(before);
    }

    /** Air and barriers on our sound paths enabled (setting); Sound Physics does not override them — path is ours. */
    public static boolean pathEffects() {
        return BOTH.path();
    }

    /** Whether Sound Physics Remastered is installed. */
    private static boolean soundPhysics() {
        if (soundPhysics == null) soundPhysics = ModList.get().isLoaded("sound_physics_remastered");
        return soundPhysics;
    }

    /**
     * High fraction surviving d blocks of air: 5 kHz attenuation at world's surface-air humidity
     * ({@link ua.zentix.base.api.Air#surfaceHumidity}: clear — 33 dB/km, rain — 27).
     */
    public static float air(double d) {
        if (!pathEffects()) return 1;
        return (float) Math.pow(10, -Air.alphaAt(HIGHS_HZ, humidity()) * d / 20);
    }

    /**
     * Solid blocks between ear and point (hill, house): 1 — direct path, 0 — blocked. Foliage is not a barrier:
     * it barely blocks sound (ISO 9613-2, annex A: ~1 dB per 10–20 m dense canopy), while crowns on a path to a
     * low-flying projectile would alternately block and open it, making distant engine volume flutter. Client
     * world: unloaded chunks are empty, nothing is loaded.
     */
    public static float open(Vec3 from, Vec3 to) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        ClientLevel level = mc.level;
        if (!pathEffects() || level == null || player == null) return 1;
        Vec3 end = from.add(to.subtract(from).scale(reach(from, to, level::hasChunk)));
        return level.clip(new ThroughLeaves(from, end, player)).getType() == HitResult.Type.MISS ? 1 : 0;
    }

    /** Sound path from ear: barriers and air (client world and setting; substituted in checks). */
    public interface Path {
        /** Open-path fraction from {@code from} to {@code to} ({@link SoundFilters#open}). */
        float open(Vec3 from, Vec3 to);

        /** High fraction air leaves over {@code distance} blocks ({@link SoundFilters#air}). */
        float air(double distance);
    }

    /** Path in client world. */
    public static final Path WORLD = new Path() {
        @Override
        public float open(Vec3 from, Vec3 to) {
            return SoundFilters.open(from, to);
        }

        @Override
        public float air(double distance) {
            return SoundFilters.air(distance);
        }
    };

    /** Whether chunk column is loaded on client. */
    public interface Loaded {
        boolean at(int cx, int cz);
    }

    /**
     * How far a ray from {@code from} to {@code to} passes through loaded client chunks: path fraction (0..1),
     * end of last loaded column along ray (column traversal, Amanatides–Woo). Beyond, client world is empty:
     * unloaded chunk returns air, blocking nothing; tracing to the target would give the same result with an
     * order of magnitude more steps (fire at 1.9 km: ~1900 steps, only first hundreds loaded).
     */
    public static double reach(Vec3 from, Vec3 to, Loaded loaded) {
        double dx = to.x - from.x, dz = to.z - from.z;
        int cx = Mth.floor(from.x / 16), cz = Mth.floor(from.z / 16);
        int sx = dx > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        // path fraction to next column boundary in x and z, and fraction step per column
        double stepX = dx != 0 ? 16 / Math.abs(dx) : Double.POSITIVE_INFINITY, stepZ = dz != 0 ? 16 / Math.abs(dz) : Double.POSITIVE_INFINITY;
        double nextX = dx != 0 ? ((sx > 0 ? (cx + 1) * 16 - from.x : from.x - cx * 16) / Math.abs(dx)) : Double.POSITIVE_INFINITY;
        double nextZ = dz != 0 ? ((sz > 0 ? (cz + 1) * 16 - from.z : from.z - cz * 16) / Math.abs(dz)) : Double.POSITIVE_INFINITY;
        double last = 0;
        while (true) {
            double exit = Math.min(1, Math.min(nextX, nextZ));
            if (loaded.at(cx, cz)) last = exit;
            if (exit >= 1) return last;
            if (nextX < nextZ) {
                cx += sx;
                nextX += stepX;
            } else {
                cz += sz;
                nextZ += stepZ;
            }
        }
    }

    /**
     * {@link #openToward} rays: length (shorter than the nearest echo reflections: responding
     * slope is not a barrier) and inclinations (along, above, steeply upward), rad.
     */
    private static final double TOWARD_REACH = 12;
    private static final double[] TOWARD_PITCH = {0, 0.35, 0.9};

    /**
     * Whether ear is open toward {@code azimuth} for a distant source there (slope echoes): fraction of three
     * {@link #TOWARD_REACH}-block rays — along, above and steeply upward — not hitting solid (house: walls and roof;
     * window: open). For sources played past the engine: Sound Physics leaves them alone, so also needed
     * with it; disabled in settings — 1.
     */
    public static float openToward(Vec3 ear, double azimuth) {
        return pathEffects() ? openRays(ear, azimuth) : 1;
    }

    /**
     * Fraction of {@link #openToward} rays toward {@code azimuth} not hitting solid, independent of sound setting
     * (the lee of a wall in a wave's wind). No world or player — 1.
     */
    public static float openRays(Vec3 ear, double azimuth) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (mc.level == null || player == null) return 1;
        int open = 0;
        for (double pitch : TOWARD_PITCH) {
            double c = Math.cos(pitch) * TOWARD_REACH;
            Vec3 to = ear.add(Math.cos(azimuth) * c, Math.sin(pitch) * TOWARD_REACH, Math.sin(azimuth) * c);
            if (mc.level.clip(new ThroughLeaves(ear, to, player)).getType() == HitResult.Type.MISS) open++;
        }
        return open / (float) TOWARD_PITCH.length;
    }

    /** Ray through solid blocks, passing foliage. */
    private static final class ThroughLeaves extends ClipContext {
        public ThroughLeaves(Vec3 from, Vec3 to, Player player) {
            super(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        }

        /**
         * Air first, the leaves tag only for a solid shape: a ray crosses mostly air, and the tag lookup on every block
         * was 40 % of the sound rays' time during a great blast's front.
         */
        @Override
        public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
            if (state.isAir()) return Shapes.empty();
            VoxelShape shape = super.getBlockShape(state, level, pos);
            return shape.isEmpty() || state.is(BlockTags.LEAVES) ? Shapes.empty() : shape;
        }
    }

    /** Gain and highs behind barrier: blocked path 4 dB quieter and muffled (diffraction around it). */
    public static float blockedGain(float open) {
        return 1 - 0.37f * (1 - open);
    }

    public static float blockedHighs(float open) {
        return 1 - 0.8f * (1 - open);
    }

    // ---------------------------------------------------------------- sound thread

    public static void engineLoaded() {
        filter = 0;
    }

    public static void onSound(PlaySoundSourceEvent e) {
        start(e.getSound(), e.getChannel().source);
    }

    public static void onStream(PlayStreamingSourceEvent e) {
        start(e.getSound(), e.getChannel().source);
    }

    private static void start(SoundInstance sound, int source) {
        // one that goes on is wide at any bound: else one ear hears it alone
        if (sound instanceof Loud l && (l.most() > 1 || sound.isLooping())) loud(source, l.most(), l.wide());
        float gain = 1, highs = 1;
        boolean own = sound instanceof Muffled;
        if (own) {
            Muffled m = (Muffled) sound;
            gain = m.lowpassGain();
            highs = m.lowpassHighs();
        }
        gain *= BOTH.gain(sound) * Ear.under(sound);
        highs *= Math.max(0.01f, BOTH.highs(sound));
        boolean ours = gain < 0.999f || highs < 0.999f;
        // Sound Physics Remastered just set this sound's filter (at start of Channel.play, event immediately
        // afterward in the same sound-thread task)
        float[] spr = !own ? Spr.now() : null;
        // others' sounds follow hurt hearing every tick while they play (loops): their Sound Physics filter is needed later too
        if (spr != null) SPR_AT_START.put(sound, spr);
        float[] f = direct(own, gain, highs, soundPhysics(), spr);
        if (f == null) return;
        set(source, f[0], f[1]);
        if (own) ownPath(sound, source, f);
    }

    /**
     * Our sound with Sound Physics: reset its OpenAL distance air absorption ({@code AL_AIR_ABSORPTION_FACTOR},
     * set on every sound, even a 0 entry in {@code sound_rates}) to 0 as Minecraft engine does: our filter already
     * includes path air, engine sits where it is heard, so distant highs would otherwise be cut twice.
     */
    private static void ownPath(SoundInstance sound, int source, float[] f) {
        if (filter <= 0 || !soundPhysics()) return;
        AL10.alSourcef(source, EXTEfx.AL_AIR_ABSORPTION_FACTOR, 0);
        OWN.put(sound, f);
    }

    /**
     * Direct filter at sound start: gain and high fraction, or null — do not set. Our sound ({@code own}) uses
     * our filter instead of Sound Physics: path is ours, its filter saw only 3 blocks to ear, and ear barrier
     * would count twice; with Sound Physics ({@code soundPhysics}) set ours even without muffling to remove its
     * filter (including when it cannot be read). Others use ours over theirs ({@code spr}, null — absent or
     * unreadable): hearing is ours, path is theirs.
     */
    public static float @Nullable [] direct(boolean own, float gain, float highs, boolean soundPhysics, float @Nullable [] spr) {
        boolean ours = gain < 0.999f || highs < 0.999f;
        if (own) return ours || soundPhysics ? new float[]{gain, highs} : null;
        if (!ours) return null;
        return spr != null ? new float[]{gain * spr[0], highs * spr[1]} : new float[]{gain, highs};
    }

    /**
     * For a playing one-shot of ours whose way does not change: its filter again when hearing has changed. {@code was} is what
     * it returned last, null at first.
     */
    static float[] follow(SoundInstance sound, float gain, float highs, float @Nullable [] was) {
        float g = BOTH.gain(sound), h = BOTH.highs(sound);
        if (was != null && same(g, was[0], LOOP_STEP) && same(h, was[1], LOOP_STEP)) return was;
        if (was != null || g < 0.999f || h < 0.999f) update(sound, gain, highs);
        return new float[]{g, h};
    }

    /** Each tick for playing sound: new filter parameters (engine flies away, hides behind hill). */
    public static void update(SoundInstance sound, float gain, float highs) {
        ChannelAccess.ChannelHandle handle = Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.get(sound);
        if (handle == null) return;
        float g = gain * BOTH.gain(sound), h = highs * Math.max(0.01f, BOTH.highs(sound));
        // sound is ours ({@link Muffled}): path ours, Sound Physics start filter omitted ({@link #direct});
        // {@link #loops} overwrites its new evaluations after this tick
        // a loop comes nearer and goes; a one-shot stays as wide as it began
        boolean goesOn = sound instanceof Loud && sound.isLooping();
        float most = goesOn ? ((Loud) sound).most() : 1, wide = goesOn ? ((Loud) sound).wide() : 0;
        handle.execute(channel -> {
            if (goesOn) loud(channel.source, most, wide);
            set(channel.source, g, h);
            ownPath(sound, channel.source, new float[]{g, h});
        });
    }

    /**
     * Client tick (after sound tick queues Sound Physics re-evaluations on sound thread): restore our filters
     * on our sounds while it is present ({@link #OWN}), and hearing's filter on others' loops. Source filter
     * lasts until sound ends, loop lasts until removed: one started before wave would sound clear through hours
     * of deafness; one started in deafness would stay muffled afterward. Set while not 1, and once when 1 again
     * (restore Sound Physics start filter); while present, overwrites Sound Physics loop re-evaluations
     * ({@code updateMovingSounds}), as for our loops.
     */
    public static void loops() {
        SoundEngine engine = Minecraft.getInstance().getSoundManager().soundEngine;
        boolean all = restoreAll;
        restoreAll = false;
        for (Map.Entry<SoundInstance, ChannelAccess.ChannelHandle> e : engine.instanceToChannel.entrySet()) {
            SoundInstance sound = e.getKey();
            if (sound instanceof Muffled) {
                if (soundPhysics()) e.getValue().execute(channel -> {
                    float[] f = OWN.get(sound);
                    if (f != null) {
                        set(channel.source, f[0], f[1]);
                        ownPath(sound, channel.source, f);
                    }
                });
                continue;
            }
            // one-shots too: the ear closes and opens within seconds, a long one would stay as it started
            float g = BOTH.gain(sound) * Ear.under(sound), h = Math.max(0.01f, BOTH.highs(sound));
            boolean on = g < 0.999f || h < 0.999f;
            float[] was = LOOPS.get(sound);
            if (!on && was == null && !all) continue;
            if (on && was != null && !soundPhysics() && same(g, was[0], LOOP_STEP) && same(h, was[1], LOOP_STEP)) continue;
            if (on) LOOPS.put(sound, new float[]{g, h});
            else LOOPS.remove(sound);
            e.getValue().execute(channel -> {
                float[] spr = SPR_AT_START.get(sound);
                if (spr != null) set(channel.source, g * spr[0], h * spr[1]);
                else if (on) set(channel.source, g, h);
                // own filter set only if EFX exists (without it AL_DIRECT_FILTER errors, which engine would treat as its own)
                else if (filter > 0) AL10.alSourcei(channel.source, EXTEfx.AL_DIRECT_FILTER, EXTEfx.AL_FILTER_NULL);
            });
        }
    }

    /** Whether two filter values are within {@code step}, or within a tenth of the smaller of them: a step of 0.005 at 0.005 is an audible jump. */
    static boolean same(float a, float b, float step) {
        return Math.abs(a - b) < Math.min(step, 0.1f * Math.min(a, b) + 1e-6f);
    }

    /** Hearing returned at once: next {@link #loops} restores filters to all others' loops. Client thread. */
    public static void restoreLoops() {
        restoreAll = true;
    }

    /**
     * Sound Physics Remastered direct filter ({@code SoundPhysics.directFilter0}, one for all sounds — sets values
     * then copies to source before each). Other mod internals via reflection: not found — log once, and our filter
     * again replaces its filter.
     */
    private static final class Spr {
        @Nullable
        private static Field direct;
        @Nullable
        private static Object enabled;
        @Nullable
        private static Method get;
        private static boolean tried, logged;

        /** Gain and high fraction it just set on sound; null — absent, disabled or unreadable. */
        @Nullable
        public static float[] now() {
            if (!soundPhysics() || !find()) return null;
            try {
                if (!Boolean.TRUE.equals(get.invoke(enabled))) return null;
                int id = direct.getInt(null);
                if (id == 0 || !EXTEfx.alIsFilter(id)) return null;
                return new float[]{EXTEfx.alGetFilterf(id, EXTEfx.AL_LOWPASS_GAIN), EXTEfx.alGetFilterf(id, EXTEfx.AL_LOWPASS_GAINHF)};
            } catch (ReflectiveOperationException | RuntimeException ex) {
                fail(ex);
                return null;
            }
        }

        private static boolean find() {
            if (!tried) {
                tried = true;
                try {
                    Field f = Class.forName("com.sonicether.soundphysics.SoundPhysics").getDeclaredField("directFilter0");
                    f.setAccessible(true);
                    Object config = Class.forName("com.sonicether.soundphysics.SoundPhysicsMod").getField("CONFIG").get(null);
                    Object entry = config.getClass().getField("enabled").get(config);
                    get = Class.forName("de.maxhenkel.sound_physics_remastered.configbuilder.entry.ConfigEntry").getMethod("get");
                    enabled = entry;
                    direct = f;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    fail(ex);
                }
            }
            return direct != null;
        }

        private static void fail(Throwable ex) {
            if (!logged) {
                logged = true;
                LOG.warn("Sound Physics Remastered filter not readable, hurt hearing replaces it: {}", ex.toString());
            }
            direct = null;
            tried = true;
        }
    }

    /** A sound over its file ({@link Loud}): its bound in OpenAL (1 by default) and its width. A current context. */
    static void loud(int source, float most, float radius) {
        AL10.alSourcef(source, AL10.AL_MAX_GAIN, most);
        if (AL.getCapabilities().AL_EXT_SOURCE_RADIUS) AL10.alSourcef(source, EXTSourceRadius.AL_SOURCE_RADIUS, radius);
    }

    private static void set(int source, float gain, float highs) {
        if (filter == 0) filter = create();
        if (filter < 0) return;
        EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAIN, Math.max(0, Math.min(1, gain)));
        EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAINHF, Math.max(0.01f, Math.min(1, highs)));
        AL10.alSourcei(source, EXTEfx.AL_DIRECT_FILTER, filter);
    }

    private static int create() {
        try {
            long device = ALC10.alcGetContextsDevice(ALC10.alcGetCurrentContext());
            if (device == 0 || !ALC10.alcIsExtensionPresent(device, "ALC_EXT_EFX")) return -1;
            int f = EXTEfx.alGenFilters();
            EXTEfx.alFilteri(f, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_LOWPASS);
            if (AL10.alGetError() != AL10.AL_NO_ERROR) return -1;
            return f;
        } catch (RuntimeException | LinkageError ex) {
            LOG.warn("OpenAL EFX unavailable — no distance muffling or deafness for sounds: {}", ex.toString());
            return -1;
        }
    }
}
