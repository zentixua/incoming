package ua.zentix.incoming.scenario;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import ua.zentix.sandbox.Command;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.sandbox.SandboxPart;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Other players to look at, and hands of one's own: {@code folk <ahead> <right> [turn] [main] [off] [slim,cape,iron,wings,sneak,boat]} puts a player of this
 * client alone before the camera, facing the point, turned by so many degrees ({@code air}: nothing held; {@code wide} skin by default);
 * {@code folk off}; {@code act <second> attack|use|slot|screen|close|swing} does it at that second of the effect ({@code swing}: the others);
 * {@code act -1 screen}: it is open as the effect begins; {@code act off}; {@code view first|back|front}: the player's own view.
 */
@SandboxPart.Here
public final class FolkPart implements SandboxPart {
    private static final int FIRST_ID = -77_000;
    private final List<RemotePlayer> folk = new ArrayList<>();
    private final List<Command> places = new ArrayList<>();
    private final List<Command> acts = new ArrayList<>();
    private double last = Double.NaN;

    @Override
    public String name() {
        return "folk";
    }

    @Override
    public Set<String> effects() {
        return Set.of();
    }

    @Override
    public Set<String> actions() {
        return Set.of("folk", "act", "view");
    }

    @Override
    public void check(Command c) {
        switch (c.verb()) {
            case "view" -> {
                c.need(1, 1);
                c.oneOf(0, "first", "back", "front");
            }
            case "act" -> {
                if (c.args().size() == 1) c.oneOf(0, "off");
                else {
                    c.need(2, 2);
                    c.number(0);
                    c.oneOf(1, "attack", "use", "slot", "screen", "close", "swing");
                }
            }
            default -> {
                if (c.args().size() == 1) c.oneOf(0, "off");
                else {
                    c.need(2, 6);
                    c.number(0);
                    c.number(1);
                }
            }
        }
    }

    @Override
    public void run(Command c, Sandbox box) {
        Minecraft mc = Minecraft.getInstance();
        boolean off = c.args().getFirst().equals("off");
        switch (c.verb()) {
            case "view" -> mc.options.setCameraType(switch (c.args().getFirst()) {
                case "back" -> CameraType.THIRD_PERSON_BACK;
                case "front" -> CameraType.THIRD_PERSON_FRONT;
                default -> CameraType.FIRST_PERSON;
            });
            case "act" -> {
                if (off) acts.clear();
                else acts.add(c);
            }
            default -> {
                if (off) {
                    for (RemotePlayer p : folk) {
                        if (p.getVehicle() != null) p.getVehicle().remove(Entity.RemovalReason.DISCARDED);
                        p.remove(Entity.RemovalReason.DISCARDED);
                    }
                    folk.clear();
                    places.clear();
                } else stand(mc, mc.level, box, c);
            }
        }
    }

    private void stand(Minecraft mc, ClientLevel level, Sandbox box, Command c) {
        String wears = c.args().size() > 5 ? c.args().get(5) : "";
        ResourceLocation skin = ResourceLocation.withDefaultNamespace("textures/entity/player/" + (wears.contains("slim") ? "slim/alex.png" : "wide/steve.png"));
        PlayerSkin looks = new PlayerSkin(skin, null, wears.contains("cape") ? ResourceLocation.withDefaultNamespace("textures/entity/elytra.png") : null, null,
                wears.contains("slim") ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, true);
        int n = folk.size();
        RemotePlayer p = new RemotePlayer(level, new GameProfile(new UUID(7, n), "folk" + n)) {
            @Override
            public PlayerSkin getSkin() {
                return looks;
            }

            @Override
            public boolean isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart part) {
                return true;
            }

            @Override
            public boolean shouldShowName() {
                return false;
            }
        };
        p.setId(FIRST_ID - n);
        place(mc, box, p, c);
        p.setItemInHand(InteractionHand.MAIN_HAND, held(c, 3));
        p.setItemInHand(InteractionHand.OFF_HAND, held(c, 4));
        if (wears.contains("iron")) {
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        }
        if (wears.contains("wings")) p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        if (wears.contains("sneak")) p.setPose(Pose.CROUCHING);
        p.setShiftKeyDown(wears.contains("sneak"));
        level.addEntity(p);
        if (wears.contains("boat")) {
            Boat boat = new Boat(level, p.getX(), p.getY(), p.getZ());
            boat.setId(FIRST_ID - 100 - n);
            level.addEntity(boat);
            p.startRiding(boat, true);
        }
        folk.add(p);
        places.add(c);
    }

    /** Before the camera where it stands now: an effect takes it to a new place. */
    private static void place(Minecraft mc, Sandbox box, RemotePlayer p, Command c) {
        double yaw = Math.toRadians(mc.player.getYRot());
        Vec3 ahead = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 at = mc.player.position().add(ahead.scale(c.number(0))).add(right.scale(c.number(1)));
        Vec3 to = box.site().subtract(at);
        float turn = (float) (Math.toDegrees(Math.atan2(-to.x, to.z)) + c.number(2, 0));
        if (p.getVehicle() != null) p.getVehicle().moveTo(at.x, Sandbox.GROUND + 1, at.z, turn, 0);
        p.moveTo(at.x, Sandbox.GROUND + 1, at.z, turn, 0);
        p.yHeadRot = p.yHeadRotO = p.yBodyRot = p.yBodyRotO = turn;
        p.xCloak = p.xCloakO = at.x;
        p.yCloak = p.yCloakO = Sandbox.GROUND + 1;
        p.zCloak = p.zCloakO = at.z;
    }

    private static ItemStack held(Command c, int i) {
        return c.args().size() > i ? new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(c.args().get(i)))) : ItemStack.EMPTY;
    }

    @Override
    public void tick(Sandbox box) {
        double age = box.age(0);
        Minecraft mc = Minecraft.getInstance();
        if (!(age >= 0)) for (int i = 0; i < folk.size(); i++) place(mc, box, folk.get(i), places.get(i));
        for (Command c : acts) {
            double at = c.number(0);
            // before second 0: open as the effect comes
            if (at < 0 && !(age >= 0) && c.args().get(1).equals("screen") && mc.screen == null) mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            if (at < 0) continue;
            if (!(age >= at) || last >= at) continue;
            switch (c.args().get(1)) {
                case "attack" -> KeyMapping.click(mc.options.keyAttack.getKey());
                case "use" -> KeyMapping.click(mc.options.keyUse.getKey());
                case "slot" -> mc.player.getInventory().selected = (mc.player.getInventory().selected + 1) % 9;
                case "screen" -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                case "close" -> mc.setScreen(null);
                default -> folk.forEach(p -> p.swing(InteractionHand.MAIN_HAND));
            }
        }
        last = age;
    }
}
