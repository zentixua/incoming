package ua.zentix.incoming.client.nuclear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.LeftWorld;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.fright.Fright;

import java.util.ArrayList;
import java.util.List;

/**
 * Mobs shocked by a nuclear flash as this client draws them: the arms before the eyes and the bowed head after the flash
 * ({@link Fright}, by the detonation's own clock on this client, so a pause, {@code /tick freeze} and a replay hold and move
 * it), an animal's startled head, and how low one sits who hides ({@link Pose#CROUCHING}; {@link Pose#SITTING} with its arms over its head: in the open, with no way out), which the server gives and vanilla
 * syncs; vanilla's villagers draw nothing for it. When the wave comes all of them throw their arms over their heads, and who hides trembles long after.
 * <p>
 * Works on the parts of vanilla's models by their names; a model another mod put in its place that has not got them stays as
 * that mod draws it. What was moved goes back right after the mob is drawn: vanilla never sets a villager's arms itself.
 */
public final class FrightPose {
    static {
        LeftWorld.session(FrightPose::reset);
    }

    /** What the server said of one mob. */
    record Told(int detonation, Fright fright) {}

    /** One who hides: since when it sits (or stands up again), in ticks of its own life; {@code open}: under no roof, its arms over its head. */
    private record Sat(boolean down, float since, boolean open) {}

    /** Forgotten this long after the flash, s: later than any arm is down and any voice silent. */
    private static final double LIFE = 120;
    /** To sit down and to stand up, ticks. */
    private static final float SIT = 9, RISE = 22;

    private static final Int2ObjectMap<Told> TOLD = new Int2ObjectOpenHashMap<>();
    private static final Int2ObjectMap<Sat> SAT = new Int2ObjectOpenHashMap<>();
    private static final Int2FloatOpenHashMap STRUCK = new Int2FloatOpenHashMap();
    private static final List<ModelPart> MOVED = new ArrayList<>();
    private static final List<Kept> BEFORE = new ArrayList<>();

    /** A part as it was; {@link PartPose} leaves out the scale and sets it to one. */
    private record Kept(PartPose pose, float x, float y, float z) {}

    private FrightPose() {}

    public static void told(S2C.MobFright p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        for (S2C.MobFright.One one : p.mobs()) {
            Entity e = mc.level.getEntity(one.entity());
            // the number of the mob is its UUID's: one this client has not got is not drawn now, and later there is nothing to begin in the middle
            if (e == null) continue;
            TOLD.put(one.entity(), new Told(p.detonation(), Fright.of(e.getUUID(), p.detonation()).from(one.start() / 20.0)));
        }
    }

    static Int2ObjectMap<Told> all() {
        return TOLD;
    }

    /** Detonation {@code id} of this client. */
    static ClientNuclear.@Nullable Active detonation(int id) {
        for (ClientNuclear.Active a : ClientNuclear.detonations()) if (a.d.id() == id) return a;
        return null;
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!TOLD.isEmpty()) {
            TOLD.int2ObjectEntrySet().removeIf(e -> {
                ClientNuclear.Active a = detonation(e.getValue().detonation);
                return a == null || a.ticks(0) > LIFE * 20 || mc.level == null || mc.level.getEntity(e.getIntKey()) == null;
            });
        }
        if (!SAT.isEmpty()) SAT.int2ObjectEntrySet().removeIf(e -> mc.level == null || mc.level.getEntity(e.getIntKey()) == null);
        // what happens out of sight happens all the same: it is not played late when the camera turns there
        if (mc.level != null && active()) for (int id : TOLD.keySet()) {
            if (!(mc.level.getEntity(id) instanceof AbstractVillager v)) continue;
            sits(v, 0);
            strikes(v, v.tickCount);
        }
        FrightVoices.tick();
    }

    /** A replay jumped: who sat since when belongs to the moment left. */
    public static void rewound() {
        SAT.clear();
        STRUCK.clear();
    }

    public static void reset() {
        TOLD.clear();
        SAT.clear();
        STRUCK.clear();
        restore();
        FrightVoices.reset();
    }

    public static boolean active() {
        return !ClientNuclear.isEmpty() && IncomingConfig.CLIENT.mobFlashPose.get();
    }

    public static void apply(LivingEntity e, EntityModel<?> model, PoseStack pose, float partial) {
        if (!MOVED.isEmpty()) restore();
        if (e.isDeadOrDying()) return;
        Told told = TOLD.get(e.getId());
        ClientNuclear.Active a = told == null ? null : detonation(told.detonation);
        double t = a == null ? (e.tickCount + partial) / 20.0 : a.ticks(partial) / 20;
        if (model instanceof QuadrupedModel<?> q) {
            float jerk = a == null ? 0 : (float) told.fright.jerk(t);
            if (jerk > 0) {
                move(q.head);
                q.head.xRot -= 0.55f * jerk;
                q.head.yRot += 0.35f * jerk * told.fright.side();
            }
            return;
        }
        // the server gives this pose to them alone; a player who sneaks has it too, and vanilla draws that
        float low = e instanceof AbstractVillager || e.getPose() == Pose.SITTING || SAT.containsKey(e.getId()) ? sits(e, partial) : 0;
        Sat sat = SAT.get(e.getId());
        if (told == null && low <= 0) return;
        Fright f = told == null ? null : told.fright;
        float now = e.tickCount + partial, up = a == null ? 0 : (float) f.raised(t), brace = 0, fear = 0;
        // the wave: arms over the head, and long trembling after
        for (ClientNuclear.Active w : ClientNuclear.detonations()) {
            double met = (w.ticks(partial) - w.d.arrivalTicks(e.position().distanceTo(w.d.burst()))) / 20;
            if (met < -1 || met > 30) continue;
            if (f == null) f = Fright.of(e.getUUID(), w.d.id());
            brace = Math.max(brace, (float) f.brace(met, low <= 0));
            if (met > 0) fear = Math.max(fear, (float) Math.exp(-met / 9));
        }
        if (sat != null && sat.open) {
            brace = Math.max(brace, low);
            if (f == null) f = Fright.of(e.getUUID(), 0);
        }
        float ring = e instanceof AbstractVillager ? strikes(e, now) : 0;
        if (up <= 0 && low <= 0 && brace <= 0 && ring <= 0) return;
        float shiver = 0, bow = 0, side = 1, high = 0, duck = 0;
        if (f != null) {
            float still = up;
            up = Math.max(up, brace);
            // two rates that never meet: a shiver, not a swing
            shiver = up * (float) (Math.sin(t * 41) + Math.sin(t * 57 + 1)) * 0.022f;
            // it gives way at the start, then breathes hard: no statue
            float flinch = still > 0 ? (float) f.flinch(t) : 0, breath = up * (float) Math.sin(t * 8.5 + 6 * f.lot(1));
            bow = (float) f.bow() + 0.22f * flinch + 0.045f * breath;
            // no two hold the arms alike, and some duck low
            high = 0.3f * (float) (f.lot(2) - 0.5) - 0.12f * flinch;
            duck = up * (0.15f + 0.6f * (float) (f.lot(3) * f.lot(3))) + 0.35f * flinch + 0.03f * breath + 0.5f * brace;
            side = f.side();
        }
        if (low > 0) {
            // it sits, trembles, most after the wave, and breathes
            shiver += low * (float) (Math.sin(now * 1.7 + e.getId()) + Math.sin(now * 2.3)) * (0.008f + 0.022f * fear);
            bow += 0.25f * brace * low;
            shiver += low * (float) Math.sin(now * (0.13 + 0.12 * fear) + e.getId() * 1.3) * 0.045f;
        }
        if (model instanceof VillagerModel<?> v) villager(v.root(), pose, up, low, bow, side, shiver, high, duck, ring);
        else if (model instanceof IllagerModel<?> v) illager(e, v.root(), up, low, bow, side, shiver, high);
        else if (model instanceof HumanoidModel<?> h) humanoid(h, up, low, bow, side, shiver, high);
    }

    /** The arms of one who strikes the bell, 0…1: out at once, back in a third of a second. Its swing comes from the server; vanilla draws none for a villager. */
    private static float strikes(LivingEntity e, float now) {
        if (e.swinging) {
            e.swinging = false;
            STRUCK.put(e.getId(), now);
        }
        float x = now - STRUCK.getOrDefault(e.getId(), Float.NEGATIVE_INFINITY);
        if (!(x >= 0 && x < 9)) return 0;
        return x < 2 ? x / 2 : (1 - (x - 2) / 7) * (1 - (x - 2) / 7);
    }

    /** How low it sits, 0…1. */
    private static float sits(LivingEntity e, float partial) {
        boolean open = e.getPose() == Pose.SITTING, down = open || e.getPose() == Pose.CROUCHING;
        Sat s = SAT.get(e.getId());
        float now = e.tickCount + partial;
        if (s == null) {
            if (!down) return 0;
            // one that comes into view already hidden sits already
            SAT.put(e.getId(), s = new Sat(true, e.tickCount < 5 ? -SIT : now, open));
        } else if (s.down != down) {
            float was = share(s, now);
            SAT.put(e.getId(), s = new Sat(down, now - (down ? SIT * was : RISE * (1 - was)), down ? open : s.open));
        }
        float x = share(s, now);
        if (!s.down && x <= 0) SAT.remove(e.getId());
        return x * x * (3 - 2 * x);
    }

    private static float share(Sat s, float now) {
        float x = Mth.clamp((now - s.since) / (s.down ? SIT : RISE), 0, 1);
        return s.down ? x : 1 - x;
    }

    private static void villager(ModelPart root, PoseStack pose, float up, float low, float bow, float side, float shiver, float high, float duck, float ring) {
        if (!root.hasChild("head") || !root.hasChild("arms") || !root.hasChild("body") || !root.hasChild("left_leg") || !root.hasChild("right_leg")) return;
        ModelPart head = root.getChild("head"), arms = root.getChild("arms"), body = root.getChild("body");
        move(head, arms, body, root.getChild("left_leg"), root.getChild("right_leg"));
        // a game's body follows its head half a second late, and turned about when the arms had long been up: here they are one
        float turn = head.yRot * up;
        pose.mulPose(Axis.YP.rotation(turn));
        head.yRot -= turn;
        cower(root, up, low, duck);
        head(head, up, low, bow, side, shiver);
        float raise = Math.max(up, low * 0.35f);
        arms.xRot = Mth.lerp(raise, arms.xRot, -2.2f + high) + shiver;
        arms.y = Mth.lerp(raise, arms.y, arms.y - 1);
        arms.z = Mth.lerp(raise, arms.z, -5);
        // the bell: both arms out and back, the body behind them
        arms.xRot -= 0.75f * ring;
        arms.z -= 1.5f * ring;
        head.xRot += 0.12f * ring;
    }

    private static void illager(LivingEntity e, ModelPart root, float up, float low, float bow, float side, float shiver, float high) {
        if (!root.hasChild("head") || !root.hasChild("arms") || !root.hasChild("left_arm") || !root.hasChild("right_arm")) return;
        ModelPart head = root.getChild("head"), arms = root.getChild("arms"), left = root.getChild("left_arm"), right = root.getChild("right_arm");
        move(head, arms, left, right);
        head(head, up, low, bow, side, shiver);
        boolean crossed = arms.visible;
        if (!crossed && !e.getMainHandItem().isEmpty()) return;
        // the arms it carries crossed come apart: the model has both
        arms.visible = false;
        left.visible = right.visible = true;
        if (crossed) {
            left.xRot = right.xRot = -0.75f;
            left.yRot = 0.5f;
            right.yRot = -0.5f;
        }
        shield(left, right, up, side, shiver, high);
    }

    private static void humanoid(HumanoidModel<?> h, float up, float low, float bow, float side, float shiver, float high) {
        move(h.head, h.hat, h.leftArm, h.rightArm);
        head(h.head, up, low, bow, side, shiver);
        h.hat.copyFrom(h.head);
        shield(h.leftArm, h.rightArm, up, side, shiver, high);
        if (h instanceof PlayerModel<?> p) {
            move(p.leftSleeve, p.rightSleeve);
            p.leftSleeve.copyFrom(p.leftArm);
            p.rightSleeve.copyFrom(p.rightArm);
        }
    }

    /** Two free arms before the eyes, one a little above the other. */
    private static void shield(ModelPart left, ModelPart right, float up, float side, float shiver, float high) {
        left.xRot = Mth.lerp(up, left.xRot, -2.0f + high - 0.18f * side) + shiver;
        right.xRot = Mth.lerp(up, right.xRot, -2.0f + high + 0.18f * side) + shiver;
        left.yRot = Mth.lerp(up, left.yRot, 0.75f);
        right.yRot = Mth.lerp(up, right.yRot, -0.75f);
        left.zRot = Mth.lerp(up, left.zRot, 0);
        right.zRot = Mth.lerp(up, right.zRot, 0);
        left.z -= 1.5f * up;
        right.z -= 1.5f * up;
    }

    private static void head(ModelPart head, float up, float low, float bow, float side, float shiver) {
        head.xRot = Mth.lerp(up, head.xRot, bow) + 0.45f * low * (1 - up) + shiver;
        head.yRot = Mth.lerp(up, head.yRot, head.yRot * 0.4f + 0.12f * side);
        head.zRot += 0.06f * up * side;
    }

    /** The body bends a little and sinks: the robe hides the knees. */
    private static void cower(ModelPart root, float up, float low, float duck) {
        float bend = 0.05f * up + 0.06f * duck + 0.3f * low;
        ModelPart body = root.getChild("body");
        // about the hips: the shoulders come forward and down, the feet stay
        float fwd = 12 * Mth.sin(bend), down = 12 * (1 - Mth.cos(bend)) + 4.5f * Math.max(low, 0.75f * duck);
        body.xRot = bend;
        for (String s : new String[]{"head", "arms", "body"}) {
            ModelPart p = root.getChild(s);
            p.z -= fwd;
            p.y += down;
        }
    }

    private static void move(ModelPart... parts) {
        for (ModelPart p : parts) {
            MOVED.add(p);
            BEFORE.add(new Kept(p.storePose(), p.xScale, p.yScale, p.zScale));
        }
    }

    private static void restore() {
        // backwards: a part moved twice ends as it was first
        for (int i = MOVED.size() - 1; i >= 0; i--) {
            ModelPart p = MOVED.get(i);
            Kept k = BEFORE.get(i);
            p.loadPose(k.pose);
            p.xScale = k.x;
            p.yScale = k.y;
            p.zScale = k.z;
        }
        MOVED.clear();
        BEFORE.clear();
    }

    /** The mob is drawn: the model it shares with others is as it was. */
    public static void drawn(RenderLivingEvent.Post<?, ?> e) {
        if (!MOVED.isEmpty()) restore();
    }
}
