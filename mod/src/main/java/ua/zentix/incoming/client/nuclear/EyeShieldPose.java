package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ElytraItem;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import ua.zentix.incoming.IncomingConfig;

/**
 * Puts {@link EyeShieldBody} on a player's model after the game and other mods have posed it ({@code EyeShieldPoseMixin}). Only while the
 * player itself is drawn: the same model poses the bare arm of the first person, which has its own ({@link EyeShieldHand}).
 */
public final class EyeShieldPose {
    private static AbstractClientPlayer drawn;
    /** The model that player is drawn with: only it is put back afterwards, so no other is posed. */
    private static PlayerModel<?> model;
    /** What the game's own animation never sets back. */
    private static ModelPart cape;
    private static float headZ, headRoll, bodyZ;

    private EyeShieldPose() {}

    public static void before(RenderPlayerEvent.Pre e) {
        drawn = EyeShields.none() || IncomingConfig.CLIENT.flashHand.get() == ua.zentix.incoming.Atmosphere.Length.OFF ? null : (AbstractClientPlayer) e.getEntity();
        model = e.getRenderer().getModel();
    }

    public static void after(RenderPlayerEvent.Post e) {
        drawn = null;
        if (cape == null) return;
        cape.xRot = 0;
        cape = null;
        PlayerModel<AbstractClientPlayer> m = e.getRenderer().getModel();
        m.head.z = headZ;
        m.head.zRot = headRoll;
        m.body.z = bodyZ;
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
    }

    /** End of the player model's animation. */
    public static void pose(PlayerModel<?> m, LivingEntity of, ModelPart cloak) {
        if (drawn == null || drawn != of || m != model || m.swimAmount >= 1 || drawn.isFallFlying() || drawn.isAutoSpinAttack()) return;
        EyeShields.Raised r = EyeShields.of(drawn);
        if (r == null) return;
        // once a drawing, however often another mod poses the model anew
        if (cape == null) {
            cape = cloak;
            headZ = m.head.z;
            headRoll = m.head.zRot;
            bodyZ = m.body.z;
        } else {
            m.head.z = headZ;
            m.head.zRot = headRoll;
            m.body.z = bodyZ;
        }
        int side = r.side() == HumanoidArm.LEFT ? 1 : -1;
        ModelPart arm = side > 0 ? m.leftArm : m.rightArm, other = side > 0 ? m.rightArm : m.leftArm;
        EyeShieldBody.Pose p = new EyeShieldBody.Pose();
        p.headX = m.head.x;
        p.headY = m.head.y;
        p.headZ = m.head.z;
        p.headPitch = m.head.xRot;
        p.headYaw = m.head.yRot;
        p.headRoll = m.head.zRot;
        p.bodyY = m.body.y;
        p.bodyZ = m.body.z;
        p.bodyPitch = m.body.xRot;
        read(p.arm, arm);
        read(p.other, other);
        float neckY = p.headY, neckZ = p.headZ, back = p.bodyPitch;
        // wings stay upright behind the back, whatever the body does
        boolean wings = drawn.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ElytraItem;
        // the arms swim: ours gives way as the body lies down
        EyeShieldBody.apply(p, r.pose(), r.much() * (1 - m.swimAmount), side, wings ? 0.2f : m.crouching ? 0.35f : 1);
        m.head.y = p.headY;
        m.head.z = p.headZ;
        m.head.xRot = p.headPitch;
        m.head.yRot = p.headYaw;
        m.head.zRot = p.headRoll;
        m.body.y = p.bodyY;
        m.body.z = p.bodyZ;
        m.body.xRot = p.bodyPitch;
        write(p.arm, arm);
        write(p.other, other);
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightSleeve.copyFrom(m.rightArm);
        // the cape hangs from the neck, drawn turned about (CapeLayer): it goes with the back
        cloak.y += p.headY - neckY;
        cloak.z -= p.headZ - neckZ;
        cloak.xRot = -(p.bodyPitch - back);
    }

    private static void read(EyeShieldBody.Limb l, ModelPart from) {
        l.x = from.x;
        l.y = from.y;
        l.z = from.z;
        l.pitch = from.xRot;
        l.yaw = from.yRot;
        l.roll = from.zRot;
    }

    private static void write(EyeShieldBody.Limb l, ModelPart to) {
        to.x = l.x;
        to.y = l.y;
        to.z = l.z;
        to.xRot = l.pitch;
        to.yRot = l.yaw;
        to.zRot = l.roll;
    }
}
