package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.sandbox.Command;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.sandbox.SandboxPart;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Mobs under a nuclear flash: {@code fright <village|one|kinds|poses> <kt> [metres] [site]}, an air burst that far north of the point
 * (default 2500 m). {@code village}: a plains village of the game with eighteen villagers in its streets besides its own;
 * {@code one}: a villager before a house; {@code poses}: four that stand still, seen from the front, the side and behind; {@code kinds}: one of each that covers its eyes, a cow and a zombie. The second 0 is the
 * flash. The place is the site's number × 1000 blocks east: a burst leaves ruins, so take a new number, or restart the sandbox
 * between bursts for its memory.
 */
@SandboxPart.Here
public final class FrightPart implements SandboxPart {
    private static final int STREETS = 18;
    private static final String[] KINDS = {"wandering_trader", "witch", "evoker", "piglin{IsImmuneToZombification:1b}", "vindicator", "cow", "zombie{ArmorItems:[{},{},{},{id:\"minecraft:iron_helmet\",count:1}]}"};
    private final Set<Integer> known = new HashSet<>();

    @Override
    public String name() {
        return "fright";
    }

    @Override
    public Set<String> effects() {
        return Set.of("fright");
    }

    @Override
    public void check(Command c) {
        c.need(2, 4);
        c.oneOf(0, "village", "one", "kinds", "poses");
        for (int i = 1; i < c.args().size(); i++) c.number(i);
    }

    @Override
    public void run(Command c, Sandbox box) {
        String what = c.args().getFirst();
        double away = c.number(2, 2500);
        box.site(Sandbox.HOME.add(c.number(3, 1) * 1000, 0, 0));
        box.placeCamera();
        Vec3 at = box.site();
        box.onSite(() -> box.onServer(s -> build(s, at, what)), what.equals("village") ? 160 : 40, Minecraft.getInstance().levelRenderer::hasRenderedAllSections, () -> {
            known.clear();
            ClientNuclear.detonations().forEach(a -> known.add(a.d.id()));
            box.effect(s -> {
                // they stand where they were put until now
                Sandbox.console(s, "execute as @e[tag=fright" + (what.equals("poses") ? ",tag=never" : "") + "] run data merge entity @s {NoAI:0b}");
                Sandbox.console(s, String.format(Locale.ROOT, "incoming nuke now at %.1f %.1f %.1f %d air", at.x, at.y, at.z - away, (int) c.number(1)));
            }, () -> ClientNuclear.detonations().stream().filter(a -> !known.contains(a.d.id())).findFirst().ifPresent(a -> box.begin()));
        });
    }

    private static void build(MinecraftServer s, Vec3 at, String what) {
        ServerLevel level = s.overworld();
        BlockPos o = BlockPos.containing(at);
        Sandbox.console(s, "gamerule doMobSpawning false");
        switch (what) {
            case "village" -> {
                Sandbox.console(s, String.format(Locale.ROOT, "place structure minecraft:village_plains %d %d %d", o.getX(), o.getY(), o.getZ()));
                for (int i = 0, n = 0; n < STREETS && i < 400; i++) {
                    double a = i * 2.4, r = 4 + 1.6 * Math.sqrt(i) * 1.6;
                    int x = (int) Math.floor(at.x + r * Math.cos(a)), z = (int) Math.floor(at.z + r * Math.sin(a));
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    if (y > o.getY() + 1 || !level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) continue;
                    n++;
                    summon(s, "villager", x + 0.5, y, z + 0.5, i * 47, true);
                }
                int all = level.getEntitiesOfClass(Villager.class, new AABB(o).inflate(96)).size();
                ua.zentix.incoming.Incoming.LOG.info("SANDBOX fright: {} villagers", all);
            }
            case "one" -> {
                summon(s, "villager{VillagerData:{type:plains,profession:farmer,level:2}}", at.x, at.y, at.z, 180, false);
                Sandbox.console(s, String.format(Locale.ROOT, "place template minecraft:village/plains/houses/plains_small_house_1 %d %d %d", o.getX() + 7, o.getY() - 1, o.getZ() + 4));
            }
            case "poses" -> {
                float[] yaw = {180, 230, 270, 0};
                for (int i = 0; i < 4; i++) summon(s, "villager{VillagerData:{type:" + (i % 2 == 0 ? "plains" : "savanna") + ",profession:none,level:1}}", at.x + 2.1 - i * 1.4, at.y, at.z, yaw[i], false);
            }
            default -> {
                for (int i = 0; i < KINDS.length; i++) summon(s, KINDS[i], at.x + (i - 3) * 2, at.y, at.z, 180, false);
            }
        }
    }

    private static void summon(MinecraftServer s, String who, double x, double y, double z, float yaw, boolean free) {
        int nbt = who.indexOf('{');
        String id = nbt < 0 ? who : who.substring(0, nbt), rest = nbt < 0 ? "" : "," + who.substring(nbt + 1, who.length() - 1);
        Sandbox.console(s, String.format(Locale.ROOT, "summon %s %.2f %.2f %.2f {PersistenceRequired:1b,Rotation:[%.1ff,0f],NoAI:%s,Tags:[\"fright\"]%s}", id, x, y, z, yaw, free ? "0b" : "1b", rest));
    }
}
