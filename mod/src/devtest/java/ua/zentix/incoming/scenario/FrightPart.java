package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ua.zentix.sandbox.Command;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.sandbox.SandboxPart;

import java.util.Locale;
import java.util.Set;

/**
 * Mobs under a nuclear flash: {@code fright <village|one|kinds|poses> <kt> [metres] [site]}, an air burst that far north of the point
 * (default 2500 m). {@code village}: a plains village of the game whose villagers all stand in its streets, sixteen of them;
 * {@code one}: a villager before a house; {@code poses}: four that stand still, seen from the front, the side and behind; {@code kinds}: one of each that covers its eyes, a cow and a zombie. The second 0 is the
 * flash, almost 4 s after the villagers come to life: a film may begin at −3. The villagers have the same numbers in every take, so a film and its sound, taken apart, have the same gasps and starts. The place is the site's number × 1000 blocks east (a village's: 6, any other's: 1): a burst leaves ruins, so take a new number, or restart the sandbox
 * between bursts for its memory.
 */
@SandboxPart.Here
public final class FrightPart implements SandboxPart {
    private static final ua.zentix.incoming.IncomingConfig.Server SERVER = ua.zentix.incoming.IncomingConfig.SERVER;
    private static final int STREETS = 16, LEAD = 75;
    /** The village with a street that is open to the north: its bell, its houses and the ball in one picture, {@code cam 4.24 1.7 45 2.0 -42}. */
    private static final int STREET = 6;
    private static final String[] KINDS = {"wandering_trader", "witch", "villager", "piglin{IsImmuneToZombification:1b}", "vindicator", "cow", "zombie{ArmorItems:[{},{},{},{id:\"minecraft:iron_helmet\",count:1}]}"};

    private boolean listens;
    /** The burst waits for its tick. */
    private String burst;
    private int at, seen = -1;
    private boolean free, fast;
    private volatile ua.zentix.incoming.IncomingConfig.ScalePreset scale;

    /** Every voice of the scene to the log: whose, when, how far. */
    private void listen(Sandbox box) {
        if (listens) return;
        listens = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent e) -> {
            var v = e.getSound();
            String path = v.getSound().getLocation().getPath();
            if (!path.startsWith("mob/villager") && !path.startsWith("block/bell")) return;
            Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            ua.zentix.incoming.Incoming.LOG.info("SANDBOX voice at {} s: {} {} pitch {} at {} m", String.format(Locale.ROOT, "%.2f", box.age(0)), v.getLocation(), v.getSound().getLocation(),
                    String.format(Locale.ROOT, "%.2f", v.getPitch()), Math.round(ear.distanceTo(new Vec3(v.getX(), v.getY(), v.getZ()))));
        });
    }

    @Override
    public String name() {
        return "fright";
    }

    @Override
    public Set<String> effects() {
        return Set.of("fright");
    }

    @Override
    public boolean foreseen(Command c) {
        return true;
    }

    @Override
    public void check(Command c) {
        c.need(2, 4);
        c.oneOf(0, "village", "one", "kinds", "poses");
        for (int i = 1; i < c.args().size(); i++) c.number(i);
    }

    @Override
    public void run(Command c, Sandbox box) {
        listen(box);
        String what = c.args().getFirst();
        double away = c.number(2, 2500);
        box.site(Sandbox.HOME.add(c.number(3, what.equals("village") ? STREET : 1) * 1000, 0, 0));
        box.placeCamera();
        Vec3 at = box.site();
        box.onSite(() -> box.onServer(s -> build(s, at, what)), what.equals("village") ? 160 : what.equals("one") ? 100 : 40, Minecraft.getInstance().levelRenderer::hasRenderedAllSections, () -> {
            // 0 kt: the scene alone, to choose a camera
            if (c.number(1) == 0) {
                box.begin();
                return;
            }
            burst = String.format(Locale.ROOT, "incoming nuke now at %.1f %.1f %.1f %d air", at.x, at.y, at.z - away, (int) c.number(1));
            free = !what.equals("poses");
            fast = what.equals("one");
            // a street that lives: they go about their day until the flash, but not before the take
            if (what.equals("village")) box.onServer(s -> Sandbox.console(s, "execute as @e[tag=fright] run data merge entity @s {NoAI:0b}"));
            this.at = box.tick() + LEAD;
            box.begin(this.at);
        });
    }

    /** What each villager does goes to the log every two seconds after the flash. */
    @Override
    public void tick(Sandbox box) {
        // the order is carried out within this tick of the server, the client knows of it a tick later
        if (burst != null && box.tick() >= at - 1) {
            String order = burst;
            burst = null;
            box.onServer(s -> {
                // they stand where they were put until now
                if (free) Sandbox.console(s, "execute as @e[tag=fright] run data merge entity @s {NoAI:0b}");
                if (fast) Sandbox.console(s, "attribute @e[tag=fright,limit=1] minecraft:generic.movement_speed base set 0.5");
                // the wave of a player's world: the sandbox's own is that of real life, too early for the scene
                scale = SERVER.scalePreset.get();
                SERVER.scalePreset.set(ua.zentix.incoming.IncomingConfig.ScalePreset.GAME);
                Sandbox.console(s, order);
            });
        }
        // a server that works in real time may need a second to lay the burst's ground: sound and film are put together by this line
        for (var a : ua.zentix.incoming.client.nuclear.ClientNuclear.detonations()) {
            if (a.d.id() == seen || Double.isNaN(box.age(0)) || box.age(0) < -0.5) continue;
            seen = a.d.id();
            ua.zentix.incoming.Incoming.LOG.info("SANDBOX flash at {} s", String.format(Locale.ROOT, "%.2f", box.age(0) - a.ticks(0) / 20));
        }
        // the burst takes the scale with it when it comes, a few ticks after the order
        if (scale != null && box.age(0) > 1) {
            var was = scale;
            scale = null;
            box.onServer(s -> SERVER.scalePreset.set(was));
        }
        if (!Double.isNaN(box.age(0)) && box.tick() % 20 == 0) stuck(box);
        if (Double.isNaN(box.age(0)) || box.tick() % 40 != 0) return;
        Vec3 at = box.site();
        box.onServer(s -> {
            StringBuilder out = new StringBuilder();
            for (net.minecraft.world.entity.PathfinderMob m : s.overworld().getEntitiesOfClass(net.minecraft.world.entity.PathfinderMob.class, new AABB(BlockPos.containing(at)).inflate(96))) {
                var g = ua.zentix.incoming.nuclear.fright.Frights.goal(m);
                if (g != null) out.append(String.format(Locale.ROOT, "%n  %s %d at %.1f %.1f: %s%s", m.getType().toShortString(), m.getId(), m.getX() - at.x, m.getZ() - at.z, g,
                        ua.zentix.incoming.nuclear.MobPanic.fleeing(m) ? " flees" : ""));
            }
            ua.zentix.incoming.Incoming.LOG.info("SANDBOX fright at {} s:{}", String.format(Locale.ROOT, "%.1f", box.age(0)), out);
        });
    }

    /** Where each stood a second ago; touched by the server alone. */
    private final java.util.Map<Integer, Vec3> stood = new java.util.HashMap<>();

    /** Who runs and has come no further within a second: where, on what, and where its way leads. */
    private void stuck(Sandbox box) {
        Vec3 at = box.site();
        double age = box.age(0);
        box.onServer(s -> {
            ServerLevel level = s.overworld();
            for (net.minecraft.world.entity.PathfinderMob m : level.getEntitiesOfClass(net.minecraft.world.entity.PathfinderMob.class, new AABB(BlockPos.containing(at)).inflate(96))) {
                var g = ua.zentix.incoming.nuclear.fright.Frights.goal(m);
                Vec3 was = stood.put(m.getId(), m.position());
                if (g == null || was == null || !g.toString().startsWith("RUN") && !ua.zentix.incoming.nuclear.MobPanic.fleeing(m) || g.covering() || g.hiding() || g.tolling() || was.distanceTo(m.position()) > 0.7) continue;
                var way = m.getNavigation().getPath();
                BlockPos in = m.blockPosition();
                ua.zentix.incoming.Incoming.LOG.info("SANDBOX stuck at {} s: {} at {} on {} in {} {}; way {}", String.format(Locale.ROOT, "%.1f", age), m.getId(), String.format(Locale.ROOT, "%.2f %.2f %.2f", m.getX() - at.x, m.getY(), m.getZ() - at.z),
                        level.getBlockState(in.below()).getBlock(), level.getBlockState(in).getBlock(), g, way == null || way.isDone() ? "none, wants " + m.getBrain().getMemoryInternal(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET).map(w -> w.getTarget().currentBlockPosition().toShortString()).orElse("nothing") : way.getNextNodeIndex() + "/" + way.getNodeCount() + " next " + way.getNextNodePos().toShortString() + " type " + way.getNextNode().type + " in " + level.getBlockState(way.getNextNodePos()).getBlock());
            }
        });
    }

    private static void build(MinecraftServer s, Vec3 at, String what) {
        ServerLevel level = s.overworld();
        BlockPos o = BlockPos.containing(at);
        Sandbox.console(s, "gamerule doMobSpawning false");
        // witches and illagers vanish on Peaceful
        Sandbox.console(s, "difficulty easy");
        switch (what) {
            case "village" -> {
                Sandbox.console(s, String.format(Locale.ROOT, "place structure minecraft:village_plains %d %d %d", o.getX(), o.getY(), o.getZ()));
                // the command lays piles of hay without a word to the clients, as for a chunk nobody has yet: they would appear with the wave's ruins
                for (BlockPos p : BlockPos.betweenClosed(o.offset(-80, 0, -80), o.offset(80, 8, 80))) {
                    if (level.isLoaded(p) && !level.getBlockState(p).isAir()) level.getChunkSource().blockChanged(p);
                }
                level.getEntitiesOfClass(Villager.class, new AABB(o).inflate(96)).forEach(net.minecraft.world.entity.Entity::discard);
                // they stroll into the camera, which has no body
                for (String e : new String[]{"iron_golem", "cat"}) Sandbox.console(s, "kill @e[type=" + e + "]");
                // vanilla's villagers step from some houses' stairs onto the walls beside them and stay there, flash or no flash
                for (BlockPos p : BlockPos.betweenClosed(o.offset(-24, 0, -24), o.offset(24, 1, 24))) {
                    if (!level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.TORCH) || !level.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.WALLS)) continue;
                    level.removeBlock(p, false);
                    level.removeBlock(p.below(), false);
                }
                // under the camera, out of its sight: no way of a mob leads over it (in a room, one cell)
                BlockPos eye = s.getPlayerList().getPlayers().getFirst().blockPosition();
                int wide = level.canSeeSky(eye.above(2)) ? 1 : 0;
                if (eye.getY() < o.getY() + 3) for (BlockPos p : BlockPos.betweenClosed(eye.offset(-wide, 0, -wide), eye.offset(wide, 0, wide))) {
                    BlockPos g = new BlockPos(p.getX(), wide == 0 ? eye.getY() - 1 : o.getY() - 1, p.getZ());
                    level.setBlock(g, net.minecraft.world.level.block.Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
                }
                for (int i = 0, n = 0; n < STREETS && i < 400; i++) {
                    double a = i * 2.4, r = 4 + 1.6 * Math.sqrt(i) * 1.6;
                    int x = (int) Math.floor(at.x + r * Math.cos(a)), z = (int) Math.floor(at.z - 3 + r * Math.sin(a));
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    // not on the camera
                    if (eye.distSqr(new BlockPos(x, eye.getY(), z)) < 25 || y > o.getY() + 1 || !level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) continue;
                    n++;
                    summon(s, "villager", x + 0.5, y, z + 0.5, i * 47, false);
                }
                int all = level.getEntitiesOfClass(Villager.class, new AABB(o).inflate(96)).size();
                ua.zentix.incoming.Incoming.LOG.info("SANDBOX fright: {} villagers", all);
            }
            case "one" -> {
                summon(s, "villager{VillagerData:{type:plains,profession:farmer,level:2},attributes:[{id:\"minecraft:generic.movement_speed\",base:0}]}", at.x, at.y, at.z, 180, true);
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

    /** The last number of a UUID is a lot: the villager of {@code one} covers its eyes for under two seconds and runs at once. */
    private static void summon(MinecraftServer s, String who, double x, double y, double z, float yaw, boolean free) {
        int nbt = who.indexOf('{');
        String id = nbt < 0 ? who : who.substring(0, nbt), rest = nbt < 0 ? "" : "," + who.substring(nbt + 1, who.length() - 1);
        Sandbox.console(s, String.format(Locale.ROOT, "summon %s %.2f %.2f %.2f {UUID:[I;77,%d,%d,%d],PersistenceRequired:1b,Rotation:[%.1ff,0f],NoAI:%s,Tags:[\"fright\"]%s}", id, x, y, z, (int) Math.round((x % 1000) * 16), (int) Math.round(z * 16), rest.contains("farmer") ? 12 : 9, yaw, free ? "0b" : "1b", rest));
    }
}
