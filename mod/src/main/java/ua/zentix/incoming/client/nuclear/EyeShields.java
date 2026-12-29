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
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.registry.ModDamageTypes;

import java.util.ArrayList;
import java.util.List;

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
    private record Taken(ClientNuclear.Active of, double strength) {}

    private static final class Shield {
        /** Detonations this player has answered, by a movement or by none. */
        final List<ClientNuclear.Active> answered = new ArrayList<>(2);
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
            interrupt(mc, p, s, now);
            // a movement cut short stays so for the whole salvo; one whose flashes the world no longer has (/incoming clear, a respawn: their clocks stand still) ends with the cut
            if (s.left(ticks) <= 0) s.taken.removeIf(t -> !known.contains(t.of));
            if (s.taken.stream().allMatch(t -> t.of.ticks(0) / 20 > EyeShield.LONGEST)) s.taken.clear();
            if (s.taken.isEmpty()) s.cutAt = Double.NaN;
            s.answered.retainAll(now);
            for (ClientNuclear.Active a : now) if (!s.answered.contains(a)) answer(mc, level, p, s, a);
        }
        // done with it, or gone from here in the middle of it
        SHIELDS.int2ObjectEntrySet().removeIf(e -> e.getValue().answered.isEmpty() && e.getValue().taken.isEmpty()
                || !(level.getEntity(e.getIntKey()) instanceof AbstractClientPlayer));
    }

    /** The first sight of a detonation: whether this player flinches, how strongly, and with which arm. */
    private static void answer(Minecraft mc, ClientLevel level, AbstractClientPlayer p, Shield s, ClientNuclear.Active a) {
        s.answered.add(a);
        // one that came into view with the arm long due does not start from nothing
        boolean using = p.isUsingItem() && p.getUsedItemHand() == InteractionHand.MAIN_HAND && p.getOffhandItem().isEmpty();
        if (!able(p) || busy(mc, p) || p.isUsingItem() && !using || a.ticks(0) > EyeShield.LATE * 20 && !Replay.active()) return;
        Vec3 eye = p.getEyePosition();
        double angle = angle(p, eye, a);
        if (EyeShield.aside(angle) <= 0) return;
        FlashLight.Eye light = NukeLight.sample(level, a, eye, 0);
        double strength = EyeShield.strength(light.peakLight(), NukeLight.dayShare(FarView.ambient(level, 0)), angle, light.seen());
        if (strength <= 0) return;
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
                double felt = p instanceof LocalPlayer ? old.felt.strength : old.live ? 1 : 0;
                if (old != a && felt > 0 && old.ticks(0) > a.ticks(0)) s.remembered.add(new Taken(old, felt));
            }
        }
        s.taken.add(new Taken(a, strength));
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
        double left = s.left(now() * 20), age = s.first.ticks(world) / 20;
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
        for (Taken t : s.taken) mine.add(flash(p, t.of, t.strength, partial, own));
        all.addAll(mine);
        for (Taken t : s.remembered) all.add(flash(p, t.of, t.strength, partial, own));
        IncomingConfig.Client c = IncomingConfig.CLIENT;
        return EyeShieldPlan.of(mine, all, own ? new SceneClock.Devices(c.flashEyes.get(), c.flashHand.get(), c.flashDeafness.get(), c.mushroomRoar.get())
                : new SceneClock.Devices(Length.OFF, c.flashHand.get(), false, false));
    }

    private static SceneClock.Flash flash(AbstractClientPlayer p, ClientNuclear.Active a, double strength, float partial, boolean own) {
        double wave = a.d.arrivalTicks(p.getEyePosition(partial).distanceTo(a.d.burst())) / 20;
        // one's own has been met, whatever the law foretold
        if (own && a.felt.met < wave) wave = a.felt.met;
        return new SceneClock.Flash(a.ticks(partial) / 20, wave,
                MushroomModel.rollUpSeconds(a.d.yieldKt(), a.d.surface()) * a.d.scale(), strength);
    }
}
