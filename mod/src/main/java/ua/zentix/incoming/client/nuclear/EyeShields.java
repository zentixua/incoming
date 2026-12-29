package ua.zentix.incoming.client.nuclear;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import ua.zentix.incoming.Atmosphere.Length;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.cam.ProjectileCamera;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.nuclear.moment.SceneClock;
import ua.zentix.incoming.client.nuclear.moment.Struck;
import ua.zentix.incoming.client.nuclear.moment.Weights;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.registry.ModDamageTypes;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which players shield their eyes from a nuclear flash now, and with which arm ({@link EyeShield} is the movement). Each client decides for
 * every player it draws from the places and gazes it already has, by one law with its own: no packet, and a replay shows it too. Only
 * perception: the server's burns and eye injuries know nothing of it.
 *
 * <p>It never disturbs play: an attack, use, another item, a blow, a screen or a camera only take the arm away; nothing is asked of the input.
 * Known limit: a replay sought into the movement does not know an interruption before that moment.
 */
public final class EyeShields {
    private static final Int2ObjectOpenHashMap<Shield> SHIELDS = new Int2ObjectOpenHashMap<>();
    private static final List<ResourceKey<DamageType>> OF_THE_FLASH = List.of(ModDamageTypes.NUCLEAR_THERMAL, ModDamageTypes.PLAYER_NUCLEAR_THERMAL,
            ModDamageTypes.BURN_SHOCK, ModDamageTypes.PLAYER_BURN_SHOCK, ModDamageTypes.RADIATION, ModDamageTypes.PLAYER_RADIATION);
    /** Client ticks: the body's clock, for interruptions; it goes on under {@code /tick freeze}, where players move. */
    private static long ticks;

    /** For looking at one take: the number the choice is made by, −1: any. */
    public static int pinned = -1;

    private EyeShields() {}

    /** One flash taken by one player. */
    private static final class Taken {
        final ClientNuclear.Active of;
        /** When the arm began to answer it, s after the flash: 0 with it. */
        final double since;
        /** Now and a tick ago. */
        double strength, was;

        Taken(ClientNuclear.Active of, double strength, double since) {
            this.of = of;
            this.strength = was = strength;
            this.since = since;
        }
    }

    /** One flash and one player. */
    private static final class Meeting {
        /** What its light has done to this body. */
        final Struck struck = new Struck();
        /** When the hands were last at something else, s after the flash. */
        double busy;
        /** Why there is no arm; for the log. */
        String none = "";
    }

    /** By how much a strength may grow in a tick, as one turns to the ball. */
    private static final double GROWS = .2;

    private static final class Shield {
        /** The young detonations. */
        final Map<ClientNuclear.Active, Meeting> met = new IdentityHashMap<>(2);
        /** Those the arm is up for: one movement, however many. */
        final List<Taken> taken = new ArrayList<>(2);
        /** What this person remembered when the movement began: a later look at an old ball, or a world that has forgotten it, does not hurry an arm that is up. */
        final List<Taken> remembered = new ArrayList<>(2);
        /** How far the last movement still had the game's own hand out of the picture when this one began, 0..1. */
        float away;
        HumanoidArm arm = HumanoidArm.LEFT;
        EyeShieldTakes.Take take;
        /** The main hand was drawing, eating or blocking when the flash came, and goes on with it. */
        boolean using;
        /** The flash that began the movement: its age is the movement's, also when only a later one still holds the arm up. */
        ClientNuclear.Active first;
        /** When the movement was cut short (body's clock, ticks), and over how long, s. */
        double cutAt = Double.NaN, cutOver;
        ItemStack main = ItemStack.EMPTY, off = ItemStack.EMPTY;
        int slot, hurt;

        void cut(double now, double over) {
            if (taken.isEmpty()) return;
            if (Double.isNaN(cutAt) || cutOver > over && left(now) > 0) {
                // a slow lowering already under way goes on from where it is, faster
                double done = Double.isNaN(cutAt) ? 0 : Math.min(1, (now - cutAt) / 20 / cutOver);
                cutAt = now - done * over * 20;
                cutOver = over;
            }
        }

        double left(double now) {
            return Double.isNaN(cutAt) ? 1 : EyeShield.cut((now - cutAt) / 20, cutOver);
        }
    }

    /** What a player's arm does in this frame: the capture's channels ({@link EyeShieldTakes}) for that arm, and how much of them; {@code away}: how far the game's own hand is out of the picture. */
    record Raised(HumanoidArm side, float[] pose, Vector3f roll, float much, float hides, float away) {
        /** How far it is up, 0..1. */
        float up() { return Math.clamp(pose[EyeShieldTakes.RAISED] * much, 0, 1); }
    }

    static void reset() {
        SHIELDS.clear();
    }

    static void tick(Minecraft mc, ClientLevel level) {
        ticks++;
        List<ClientNuclear.Active> now = List.of();
        if (IncomingConfig.CLIENT.flashHand.get() != Length.OFF) {
            for (ClientNuclear.Active a : ClientNuclear.detonations()) {
                // a replay sought into the movement rebuilds the detonation as past: there the movement is shown all the same
                if (!a.live && !Replay.active() || a.ticks(0) > EyeShield.LONGEST * 20) continue;
                if (now.isEmpty()) now = new ArrayList<>(2);
                now.add(a);
            }
        }
        if (now.isEmpty() && SHIELDS.isEmpty()) return;
        List<ClientNuclear.Active> known = now;
        for (AbstractClientPlayer p : level.players()) {
            Shield s = SHIELDS.get(p.getId());
            if (s == null) {
                if (now.isEmpty()) continue;
                SHIELDS.put(p.getId(), s = new Shield());
                look(mc, p, s);
            }
            // the light leaves the eyes while the arm is up too
            for (Taken t : s.taken) if (s.met.get(t.of) instanceof Meeting m && EyeShield.aside(angle(p, p.getEyePosition(), t.of)) <= 0) m.struck.light(t.of.ticks(0) / 20, 0, false);
            interrupt(mc, p, s, now);
            again(s);
            // a movement cut later than that stays so for the whole salvo; one whose flashes the world no longer has (/incoming clear, a respawn: their clocks stand still) ends with the cut
            if (s.left(ticks) <= 0) s.taken.removeIf(t -> !known.contains(t.of));
            if (s.taken.stream().allMatch(t -> t.of.ticks(0) / 20 > EyeShield.LONGEST)) s.taken.clear();
            if (s.taken.isEmpty()) s.cutAt = Double.NaN;
            s.met.keySet().removeIf(a -> !known.contains(a));
            for (ClientNuclear.Active a : now) {
                Meeting m = s.met.get(a);
                if (m == null) s.met.put(a, m = new Meeting());
                if (s.taken.stream().noneMatch(t -> t.of == a)) answer(mc, level, p, s, a, m);
            }
            for (Taken t : s.taken) grow(level, p, t);
        }
        // done with it, or gone from here in the middle of it
        SHIELDS.int2ObjectEntrySet().removeIf(e -> e.getValue().met.isEmpty() && e.getValue().taken.isEmpty()
                || !(level.getEntity(e.getIntKey()) instanceof AbstractClientPlayer));
    }

    /**
     * Whether this player flinches at a detonation now, how strongly, and with which arm: while its light stands before the eyes ({@link Struck}), within {@link EyeShield#LATE} of coming
     * there, with the hands free and time to raise the arm before the clock lets it go. The movement runs from when all of that was so: with the flash, as a rule.
     */
    private static void answer(Minecraft mc, ClientLevel level, AbstractClientPlayer p, Shield s, ClientNuclear.Active a, Meeting m) {
        double age = a.ticks(0) / 20;
        // a replay sought into the movement shows it all the same
        boolean first = !m.struck.met(), sought = first && Replay.active();
        if (!first && m.struck.stands() && !due(m, age) && EyeShield.aside(angle(p, p.getEyePosition(), a)) > 0) return;
        double strength = 0, light = 0;
        if (able(p) && EyeShield.aside(angle(p, p.getEyePosition(), a)) > 0) {
            FlashLight.Person it = NukeLight.sample(level, a, p.getEyePosition(), 0).person();
            light = it.strength();
            strength = strength(level, p, a, it);
        }
        m.struck.light(age, light, strength > 0);
        if (!m.struck.stands()) {
            m.none = !able(p) ? "no body" : EyeShield.aside(angle(p, p.getEyePosition(), a)) <= 0 ? "turned away" : "no light";
            return;
        }
        boolean using = p.isUsingItem() && p.getUsedItemHand() == InteractionHand.MAIN_HAND && p.getOffhandItem().isEmpty();
        if (busy(mc, p) || p.isUsingItem() && !using) {
            m.none = "busy";
            m.busy = age;
            return;
        }
        double from = Math.max(m.struck.lately(), m.busy);
        if (!sought && !due(m, age) || from > 0 && !time(p, a, from)) {
            if (m.none.isEmpty()) m.none = "too late";
            return;
        }
        m.none = "";
        // the arm of an earlier flash is down again, or the world has none of its flashes any more: this one has its own
        EyeShieldPlan plan = plan(p, s, 0);
        float away = 0;
        if (plan != null && (plan.over() || s.taken.stream().noneMatch(t -> ClientNuclear.detonations().contains(t.of)))) {
            Raised was = of(p, s, 0);
            if (was != null) away = was.away;
            s.taken.clear();
            s.cutAt = Double.NaN;
        }
        if (s.taken.isEmpty()) {
            int any = pinned >= 0 ? pinned : Math.floorMod((p.getUUID().hashCode() * 31 + a.d.id()) * 0x9E3779B9 >>> 8, 1 << 20);
            s.using = p.isUsingItem();
            boolean other = s.using || any % EyeShield.RARELY == 0 && p.getOffhandItem().isEmpty();
            s.arm = other ? p.getMainArm().getOpposite() : p.getMainArm();
            var takes = EyeShieldTakes.of(other);
            s.take = takes.get(any / EyeShield.RARELY % takes.size());
            s.first = a;
            s.away = away;
            s.remembered.clear();
            for (ClientNuclear.Active old : ClientNuclear.detonations()) {
                double felt = p instanceof LocalPlayer ? old.felt.strength() : old.live ? 1 : 0;
                if (old != a && felt > 0 && old.ticks(0) > a.ticks(0)) s.remembered.add(new Taken(old, felt, 0));
            }
        }
        s.taken.add(new Taken(a, strength, from));
    }

    /** The light came before the eyes a moment ago: a reflex does not wait longer. */
    private static boolean due(Meeting m, double age) { return age <= m.struck.lately() + EyeShield.LATE; }

    /** A cut that has played out leaves the question open: who turned away may turn back, whose hands were taken for a moment may have them free ({@link #answer}). */
    private static void again(Shield s) {
        if (s.taken.isEmpty() || s.left(ticks) > 0) return;
        s.taken.removeIf(t -> {
            Meeting m = s.met.get(t.of);
            if (m == null) return false;
            double age = t.of.ticks(0) / 20;
            if (m.struck.stands() && !due(m, age)) return false;
            m.busy = age;
            return true;
        });
    }

    /** The light of {@code a} before the eyes of {@code p} now: behind a hill or a house under the open sky it is the white sky and land ({@link FlashLight#finds}). */
    private static double strength(ClientLevel level, AbstractClientPlayer p, ClientNuclear.Active a) {
        Vec3 eye = p.getEyePosition();
        double angle = angle(p, eye, a);
        return EyeShield.aside(angle) <= 0 ? 0 : strength(level, p, a, NukeLight.sample(level, a, eye, 0).person());
    }

    private static double strength(ClientLevel level, AbstractClientPlayer p, ClientNuclear.Active a, FlashLight.Person light) {
        return EyeShield.strength(light.peakLight(), NukeLight.dayShare(FarView.ambient(level, 0)), angle(p, p.getEyePosition(), a));
    }

    /** Whether an arm that begins {@code from} s after the flash is up before the clock lets it go. */
    private static boolean time(AbstractClientPlayer p, ClientNuclear.Active a, double from) {
        List<SceneClock.Flash> all = new ArrayList<>(2);
        SceneClock.Flash it = flash(p, new Taken(a, 1, from), 0, own(p));
        all.add(it);
        for (ClientNuclear.Active old : ClientNuclear.detonations()) if (old != a && old.ticks(0) > a.ticks(0)) all.add(flash(p, new Taken(old, old.live ? 1 : 0, 0), 0, own(p)));
        Weights w = SceneClock.of(it, all, devices(own(p)));
        return w != null && w.letGo() - from >= SceneClock.RAISES;
    }

    /** One who turns to the ball as the arm goes up raises it higher: what met the edge of sight was half of it. */
    private static void grow(ClientLevel level, AbstractClientPlayer p, Taken t) {
        t.was = t.strength;
        if (t.strength < 1 && t.of.ticks(0) / 20 < t.since + EyeShield.LATE && able(p)) t.strength = Math.max(t.strength, Math.min(strength(level, p, t.of), t.strength + GROWS));
    }

    private static boolean able(AbstractClientPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isSleeping();
    }

    /** The hands or the eyes are at something else: no arm, and one already up goes away at once. */
    private static boolean busy(Minecraft mc, AbstractClientPlayer p) {
        if (p.swinging || p.isAutoSpinAttack()) return true;
        // a map is held before the eyes by both hands
        if (p.getMainHandItem().getItem() instanceof MapItem && p.getOffhandItem().isEmpty()) return true;
        return p instanceof LocalPlayer && (mc.screen != null || ProjectileCamera.isActive() || mc.getCameraEntity() != p);
    }

    private static void interrupt(Minecraft mc, AbstractClientPlayer p, Shield s, List<ClientNuclear.Active> now) {
        boolean other = look(mc, p, s);
        if (s.taken.isEmpty()) return;
        s.using &= p.isUsingItem();
        if (other || !able(p) || busy(mc, p) || p.isUsingItem() && !s.using) s.cut(ticks, EyeShield.CUT);
        Vec3 eye = p.getEyePosition();
        // turned from every one of them, or they were taken away by /incoming clear, where their clock stands still
        if (s.taken.stream().allMatch(t -> !now.contains(t.of) || EyeShield.aside(angle(p, eye, t.of)) <= 0)) s.cut(ticks, EyeShield.TURNED);
    }

    /** Remembers what the player holds and suffers; whether it is another item or a new blow since the last tick. */
    private static boolean look(Minecraft mc, AbstractClientPlayer p, Shield s) {
        ItemStack main = p.getMainHandItem(), off = p.getOffhandItem();
        int slot = p.getInventory().selected;
        boolean other = !ItemStack.isSameItem(main, s.main) || !ItemStack.isSameItem(off, s.off) || slot != s.slot
                || p.hurtTime > s.hurt && !burnt(p.getLastDamageSource());
        s.main = main.copy();
        s.off = off.copy();
        s.slot = slot;
        s.hurt = p.hurtTime;
        return other;
    }

    /** What the flash itself does to a body is no blow from aside: burns, their shock, the fire it sets, radiation leave the arm up. */
    private static boolean burnt(DamageSource by) {
        return by != null && (by.is(DamageTypeTags.IS_FIRE) || OF_THE_FLASH.stream().anyMatch(by::is));
    }

    private static double angle(AbstractClientPlayer p, Vec3 eye, ClientNuclear.Active a) {
        return Math.toDegrees(Math.acos(Mth.clamp(p.getViewVector(1).dot(a.d.burst().subtract(eye).normalize()), -1, 1)));
    }

    /** The press itself, before its tick is over: the arm is on its way out in the same frame. */
    public static void pressed(InputEvent.InteractionKeyMappingTriggered e) {
        LocalPlayer p = Minecraft.getInstance().player;
        Shield s = SHIELDS.isEmpty() || p == null ? null : SHIELDS.get(p.getId());
        // keys are read before this tick is counted
        if (s != null) s.cut(ticks + 1, EyeShield.CUT);
    }

    /** The body's clock, s. */
    static double now() {
        return (ticks + (double) Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true)) / 20;
    }

    /** How much of the ball the arm before the player's own eyes hides now, 0..1. */
    static float hides() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (none() || p == null || !own(p)) return 0;
        Raised r = of(p);
        return r == null ? 0 : r.hides();
    }

    /** Diagnostics: how far the player's own arm is up now, 0..1. */
    public static float up() {
        LocalPlayer p = Minecraft.getInstance().player;
        Raised r = none() || p == null ? null : of(p);
        return r == null ? 0 : r.up();
    }

    /** Nobody's arm is up: the way out for every frame without a flash. */
    static boolean none() {
        return SHIELDS.isEmpty();
    }

    /** The player's arm in this frame; null: nothing to show. */
    @Nullable
    static Raised of(AbstractClientPlayer p) {
        Shield s = SHIELDS.get(p.getId());
        return s == null ? null : of(p, s, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
    }

    @Nullable
    private static Raised of(AbstractClientPlayer p, Shield s, float world) {
        if (s.taken.isEmpty()) return null;
        // the movement's own age: from when it began
        double left = s.left(now() * 20), age = s.first.ticks(world) / 20 - s.taken.getFirst().since;
        if (left <= 0) return null;
        EyeShieldPlan plan = plan(p, s, world);
        if (plan == null) return null;
        float much = (float) (plan.much() * left), away = (float) Math.max(EyeShield.smooth(much / .42), s.away * left * (1 - EyeShield.smooth((age - .4) / .4)));
        if (!(away > 1e-3)) return null;
        boolean mirrored = s.take.left() != (s.arm == HumanoidArm.LEFT);
        float[] pose = s.take.at(age, plan.down(), mirrored), roll = new float[3];
        s.take.roll(pose, mirrored, roll);
        return new Raised(s.arm, pose, new Vector3f(roll), much, Math.min(plan.hides(), much), away);
    }

    /** The eyes this picture is seen by: the scene's own weights hold for them. */
    private static boolean own(AbstractClientPlayer p) {
        Minecraft mc = Minecraft.getInstance();
        return mc.getCameraEntity() == p && mc.options.getCameraType().isFirstPerson();
    }

    /** The movement by the scene's clock: before the player's own eyes with what they have felt, for a body somebody looks at from where it stands. */
    @Nullable
    private static EyeShieldPlan plan(AbstractClientPlayer p, Shield s, float partial) {
        if (s.taken.isEmpty()) return null;
        boolean own = own(p);
        List<SceneClock.Flash> mine = new ArrayList<>(s.taken.size()), all = new ArrayList<>();
        for (Taken t : s.taken) mine.add(flash(p, t, partial, own));
        all.addAll(mine);
        for (Taken t : s.remembered) all.add(flash(p, t, partial, own));
        return EyeShieldPlan.of(mine, all, devices(own));
    }

    private static SceneClock.Devices devices(boolean own) {
        IncomingConfig.Client c = IncomingConfig.CLIENT;
        return own ? new SceneClock.Devices(c.flashEyes.get(), c.flashHand.get(), c.flashDeafness.get(), c.mushroomRoar.get()) : new SceneClock.Devices(Length.OFF, c.flashHand.get(), false, false);
    }

    private static SceneClock.Flash flash(AbstractClientPlayer p, Taken t, float partial, boolean own) {
        ClientNuclear.Active a = t.of;
        double wave = a.d.arrivalTicks(p.getEyePosition(partial).distanceTo(a.d.burst())) / 20;
        // one's own has been met, whatever the law foretold
        if (own && a.felt.met < wave) wave = a.felt.met;
        return new SceneClock.Flash(a.ticks(partial) / 20, wave,
                MushroomModel.rollUpSeconds(a.d.yieldKt(), a.d.surface()) * a.d.scale(), Mth.lerp(partial, t.was, t.strength), 0, t.since);
    }

    /** Why the player's own arm does not answer detonation {@code a}, for the log; empty: it does. */
    static String none(ClientNuclear.Active a) {
        LocalPlayer p = Minecraft.getInstance().player;
        Shield s = p == null ? null : SHIELDS.get(p.getId());
        Meeting m = s == null ? null : s.met.get(a);
        return m == null ? "" : m.none;
    }
}
