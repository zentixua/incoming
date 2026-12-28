package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.nuclear.fright.Fright;
import ua.zentix.incoming.registry.ModSounds;

import java.util.ArrayList;
import java.util.List;

/**
 * Voices of mobs a nuclear flash frightened: some gasp as they cover their eyes, on the run they call out, a few more when the
 * wave comes, and those who hide murmur low. Villagers' voices are the game's own files under events of ours
 * ({@code sounds.json}); other mobs use their own events. Who calls and when follows from the mob's number and the
 * detonation's age, so a paused or sought replay says nothing twice.
 * <p>
 * presentation: startled and pitiable, never tortured (no death cries), and few: a village is a scatter of voices, not a wall.
 */
final class FrightVoices {
    /** Voices at once, and those heard at all: nearer than this, blocks. */
    private static final int MOST = 5;
    private static final double HEARD = 40;
    /** Ticks between the beginnings of two voices: least and by lot. */
    private static final int GAP = 3, GAP_SPREAD = 9;
    /** The crying is over this long after the flash (then the bell has the word) and after the wave, s. */
    private static final double QUIET = 7, WAVE_QUIET = 4;
    /** Shares of mobs that gasp, that call out twice on the run, and that call out at the wave. */
    private static final double GASP = 0.5, TWICE = 0.5, WAVE = 0.35;
    /** One who hides murmurs about every so many ticks. */
    private static final int MURMUR = 500;
    private static final double MURMUR_HEARD = 14;

    private enum Say { GASP, CRY, MURMUR }

    private record Due(LivingEntity mob, Say say, double distance) {}

    private static final List<Voice> VOICES = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static double before = Double.NaN;
    private static int detonation = -1, wait;

    private FrightVoices() {}

    static void reset() {
        VOICES.clear();
        before = Double.NaN;
        wait = 0;
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (FrightPose.all().isEmpty() || mc.level == null || !IncomingConfig.CLIENT.mobFlashVoices.get()) {
            before = Double.NaN;
            return;
        }
        // the last detonation told of: a second flash begins the story anew
        int last = -1;
        for (FrightPose.Told t : FrightPose.all().values()) last = Math.max(last, t.detonation());
        ClientNuclear.Active a = FrightPose.detonation(last);
        if (a == null) return;
        double t = a.ticks(0) / 20, was = before;
        if (last != detonation) was = Double.NaN;
        detonation = last;
        before = t;
        if (Double.isNaN(was)) was = Math.max(0, t - 0.05);
        // held, sought or caught up: nothing is due in between
        if (t <= was || t - was > 0.5) return;
        VOICES.removeIf(v -> !mc.getSoundManager().isActive(v));
        if (wait > 0) wait--;
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        Due next = null;
        for (var one : FrightPose.all().int2ObjectEntrySet()) {
            if (one.getValue().detonation() != last || !(mc.level.getEntity(one.getIntKey()) instanceof LivingEntity mob) || !mob.isAlive() || mob.isSilent()) continue;
            double far = mob.position().distanceTo(ear);
            if (far > HEARD) continue;
            Say say = due(mob, one.getValue().fright(), a, was, t);
            // an animal has no word of ours, and takes nobody else's
            if (say == null || event(mob, say) == null || say == Say.MURMUR && far > MURMUR_HEARD) continue;
            if (next == null || say.ordinal() < next.say.ordinal() || say == next.say && far < next.distance) next = new Due(mob, say, far);
        }
        if (next == null || VOICES.size() >= MOST || wait > 0 && next.say != Say.GASP) return;
        speak(mc, next);
    }

    /** What the mob has to say between {@code was} and {@code t}. */
    @Nullable
    private static Say due(LivingEntity mob, Fright f, ClientNuclear.Active a, double was, double t) {
        double lot = f.voice(), other = lot * 17 % 1, third = lot * 71 % 1;
        if (lot < GASP && passes(was, t, f.start() + 0.05 + 0.15 * other)) return Say.GASP;
        double run = f.run();
        if (t < QUIET && (passes(was, t, run - 0.3 + 1.8 * other) || third < TWICE && passes(was, t, run + 1.6 + 3 * lot))) return Say.CRY;
        double wave = a.d.arrivalTicks(mob.position().distanceTo(a.d.burst())) / 20;
        if (third < WAVE && passes(was, t, wave + 0.25 + (WAVE_QUIET - 0.5) * lot)) return Say.CRY;
        if (mob.getPose() == Pose.CROUCHING && RANDOM.nextInt(MURMUR) == 0) return Say.MURMUR;
        return null;
    }

    private static boolean passes(double was, double t, double at) {
        return was < at && at <= t;
    }

    private static void speak(Minecraft mc, Due due) {
        SoundEvent event = event(due.mob, due.say);
        if (event == null) return;
        float volume = switch (due.say) {
            case GASP -> 0.75f;
            case CRY -> 0.9f;
            case MURMUR -> 0.3f;
        };
        float pitch = switch (due.say) {
            case GASP -> Mth.lerp(RANDOM.nextFloat(), 1.02f, 1.12f);
            case CRY -> Mth.lerp(RANDOM.nextFloat(), 1.0f, 1.15f);
            case MURMUR -> Mth.lerp(RANDOM.nextFloat(), 0.9f, 1.0f);
        };
        if (due.mob.isBaby()) pitch *= 1.4f;
        Voice v = new Voice(event, volume, pitch, due.mob);
        for (int i = 0; i < 6; i++) {
            v.draw(mc.getSoundManager());
            if (VOICES.stream().noneMatch(v::same)) {
                mc.getSoundManager().play(v);
                VOICES.add(v);
                wait = GAP + RANDOM.nextInt(GAP_SPREAD + 1);
                return;
            }
        }
    }

    @Nullable
    private static SoundEvent event(LivingEntity mob, Say say) {
        if (mob instanceof Villager) {
            return switch (say) {
                case GASP -> ModSounds.VILLAGER_GASP.get();
                case CRY -> ModSounds.VILLAGER_CRY.get();
                case MURMUR -> ModSounds.VILLAGER_MURMUR.get();
            };
        }
        if (say == Say.MURMUR) return null;
        if (mob instanceof WanderingTrader) return say == Say.GASP ? SoundEvents.WANDERING_TRADER_HURT : SoundEvents.WANDERING_TRADER_NO;
        if (mob instanceof Witch) return SoundEvents.WITCH_HURT;
        if (mob instanceof AbstractPiglin) return say == Say.GASP ? SoundEvents.PIGLIN_JEALOUS : SoundEvents.PIGLIN_RETREAT;
        if (mob instanceof AbstractIllager) return say == Say.GASP ? SoundEvents.PILLAGER_HURT : null;
        return null;
    }

    /** A voice that goes with its mob; its file is drawn before it plays, so that two never say the same. */
    private static final class Voice extends AbstractTickableSoundInstance {
        private final LivingEntity mob;
        @Nullable
        private WeighedSoundEvents drawn;

        Voice(SoundEvent event, float volume, float pitch, LivingEntity mob) {
            super(event, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
            this.volume = volume;
            this.pitch = pitch;
            this.mob = mob;
            tick();
        }

        void draw(SoundManager sounds) {
            drawn = super.resolve(sounds);
        }

        boolean same(Voice other) {
            return sound.getLocation().equals(other.sound.getLocation());
        }

        @Override
        public WeighedSoundEvents resolve(SoundManager sounds) {
            return drawn != null ? drawn : super.resolve(sounds);
        }

        @Override
        public void tick() {
            if (mob.isRemoved()) {
                stop();
                return;
            }
            x = mob.getX();
            y = mob.getEyeY();
            z = mob.getZ();
        }
    }
}
