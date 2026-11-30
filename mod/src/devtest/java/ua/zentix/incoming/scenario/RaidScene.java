package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.net.ClientHooks;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Raid of many strikes over a town or forest (strike-smoke review, alternative "native"): {@code INCOMING_RAID_COUNT}
 * (100) Shahed-136 blasts within {@code INCOMING_RAID_RADIUS} (150 m) over {@code INCOMING_RAID_SECONDS} (40 s), as
 * client blast packets (the sandbox raid's path: the game's look, no server crater), each with crater fuel burning at
 * its share ({@code INCOMING_RAID_FUEL}, 0.7) as the server's fuel-fire packet would start it. At each age after the last
 * blast ({@code INCOMING_RAID_AGES}, 10,60,180 s) the world is frozen and the raid is shot from outside
 * ({@code INCOMING_RAID_OUT} m south, 300, 60 m up) and from inside (the middle, 3 m over the top block, looking north):
 * frames {@code raid_<place>_<age>s_out|in}. Place {@code INCOMING_RAID_PLACE}: village or forest; time of day
 * {@code INCOMING_RAID_TIME} (6000).
 */
final class RaidScene {
    private final Consumer<String> cmd;
    private final String place;
    private final int count;
    private final double radius, seconds, fuel, out;
    private final double[] ages;
    private Vec3 site;
    private boolean siteFound, armed, fired;
    private int ticks, waitedFrom = -1;
    /** Blasts still to fire: client tick, x, z, seed. */
    private final List<double[]> queue = new ArrayList<>();
    private int lastBlast = -1, next, stage = -1, wait;
    private int fireIds = 900_000;

    RaidScene(Consumer<String> cmd) {
        this.cmd = cmd;
        place = System.getenv().getOrDefault("INCOMING_RAID_PLACE", "village");
        count = Integer.parseInt(System.getenv().getOrDefault("INCOMING_RAID_COUNT", "100"));
        radius = Double.parseDouble(System.getenv().getOrDefault("INCOMING_RAID_RADIUS", "150"));
        seconds = Double.parseDouble(System.getenv().getOrDefault("INCOMING_RAID_SECONDS", "40"));
        fuel = Double.parseDouble(System.getenv().getOrDefault("INCOMING_RAID_FUEL", "0.7"));
        out = Double.parseDouble(System.getenv().getOrDefault("INCOMING_RAID_OUT", "300"));
        String a = System.getenv().getOrDefault("INCOMING_RAID_AGES", "10,60,180");
        ages = java.util.Arrays.stream(a.split(",")).mapToDouble(Double::parseDouble).toArray();
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> frame());
    }

    private void command(String c) {
        cmd.accept(c);
    }

    /** Client tick. */
    void tick(int tick) {
        Minecraft mc = Minecraft.getInstance();
        if (tick == 40) {
            command("time set " + System.getenv().getOrDefault("INCOMING_RAID_TIME", "6000"));
            command("weather clear");
            command("gamerule doDaylightCycle false");
            command("gamerule doFireTick false");
            mc.options.hideGui = true;
            mc.options.renderDistance().set(Math.min(32, (int) (out + radius) / 16 + 4));
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var level = server.overworld();
                BlockPos at = null;
                if ("village".equals(place)) {
                    at = level.findNearestMapStructure(net.minecraft.tags.StructureTags.VILLAGE, BlockPos.ZERO, 100, false);
                } else {
                    var found = level.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.FOREST)
                            || b.is(net.minecraft.world.level.biome.Biomes.DARK_FOREST), BlockPos.ZERO.atY(64), 6400, 32, 64);
                    if (found != null) at = found.getFirst();
                }
                BlockPos s = at == null ? BlockPos.ZERO : at;
                Incoming.LOG.info("SCENARIO raid {} site {} {}", place, s.getX(), s.getZ());
                mc.execute(() -> {
                    site = new Vec3(s.getX() + 0.5, 64, s.getZ() + 0.5);
                    siteFound = true;
                    command(String.format(Locale.ROOT, "tp @s %.1f 170 %.1f 0 60", site.x, site.z));
                    mc.player.getAbilities().flying = true;
                });
            });
        }
        if (siteFound && mc.player != null) mc.player.getAbilities().flying = true;
        if (siteFound && !armed && tick % 20 == 0 && tick > 200) {
            var lr = mc.levelRenderer;
            int y = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) site.x, (int) site.z);
            BlockPos ground = BlockPos.containing(site.x, y - 1, site.z);
            boolean ready = mc.level.hasChunk((int) site.x >> 4, (int) site.z >> 4) && y > mc.level.getMinBuildHeight() + 1
                    && lr.isSectionCompiled(ground) && lr.isSectionCompiled(ground.offset((int) radius, 0, 0))
                    && lr.isSectionCompiled(ground.offset(-(int) radius, 0, 0)) && lr.isSectionCompiled(ground.offset(0, 0, (int) radius))
                    && lr.isSectionCompiled(ground.offset(0, 0, -(int) radius));
            if (waitedFrom < 0) waitedFrom = tick;
            if (ready || tick - waitedFrom > 4000) {
                site = new Vec3(site.x, y, site.z);
                Incoming.LOG.info("SCENARIO raid ground drawn {} at tick {}, ground {}", ready, tick, y);
                look(false);
                armed = true;
                java.util.Random rnd = new java.util.Random(7);
                for (int i = 0; i < count; i++) {
                    double a = 2 * Math.PI * rnd.nextDouble(), r = radius * Math.sqrt(rnd.nextDouble());
                    queue.add(new double[]{tick + 60 + Math.round(i * seconds * 20 / Math.max(count - 1, 1)), site.x + r * Math.cos(a),
                            site.z + r * Math.sin(a), i + 1, rnd.nextDouble()});
                }
            }
        }
        while (!queue.isEmpty() && queue.getFirst()[0] <= tick) {
            double[] q = queue.removeFirst();
            int x = (int) Math.floor(q[1]), z = (int) Math.floor(q[2]);
            int y = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            Vec3 pos = new Vec3(q[1], y, q[2]);
            GroundMaterial mat = GroundMaterial.sample(mc.level, BlockPos.containing(pos.x, y - 1, pos.z));
            WeaponType w = WeaponType.DRONE;
            ClientHooks.get().blast(new S2C.Blast(S2C.Blast.DRONE, pos, mat.ordinal(), (float) pos.y, (long) q[3], Optional.empty(), w.id(),
                    S2C.Blast.DOWN));
            if (q[4] < fuel) {
                List<BlockPos> cells = new ArrayList<>();
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) cells.add(new BlockPos(x + dx, y, z + dz));
                ClientHooks.get().fuelFire(new S2C.FuelFire(fireIds++, cells, 0, w.id(), mc.level.getGameTime()));
            }
            if (queue.isEmpty()) {
                fired = true;
                lastBlast = ticks;
                Incoming.LOG.info("SCENARIO raid last blast at tick {}", tick);
            }
        }
        if (!fired || stage >= 0) return;
        ticks++;
        if (next >= ages.length) {
            if (ticks >= lastBlast + 40 + (int) (ages[ages.length - 1] * 20)) {
                Incoming.LOG.info("SCENARIO done");
                mc.stop();
            }
            return;
        }
        if ((ticks - lastBlast) / 20.0 >= ages[next] - 0.05) {
            command("tick freeze");
            stage = 0;
            wait = 3;
        }
    }

    /** Outside: {@link #out} m south of the middle, 60 m up, the raid's middle 25 m up at the frame's middle; inside: the middle. */
    private void look(boolean inside) {
        Vec3 eye, at;
        if (inside) {
            Minecraft mc = Minecraft.getInstance();
            int y = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) site.x, (int) site.z);
            eye = new Vec3(site.x, y + 3, site.z);
            at = eye.add(0, 6, 100);
        } else {
            eye = site.add(0, 60, -out);
            at = site.add(0, 25, 0);
        }
        command(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f facing %.1f %.1f %.1f", eye.x, eye.y, eye.z, at.x, at.y, at.z));
    }

    /** Rendered frame: teleport, settle, shot for each view, then unfreeze (as the matter scenario). */
    private void frame() {
        if (stage < 0 || --wait > 0) return;
        Minecraft mc = Minecraft.getInstance();
        int age = (int) ages[next];
        if (stage < 4) {
            boolean inside = stage >= 2;
            String name = String.format(Locale.ROOT, "raid_%s_%ds_%s", place, age, inside ? "in" : "out");
            if (stage % 2 == 0) {
                look(inside);
                // llvmpipe needs frames for a far jump's chunks; the cloud is held
                wait = inside ? 40 : 30;
            } else {
                Incoming.LOG.info("SCENARIO raid shot {} smoke {} layer {}", name, ua.zentix.incoming.client.far.FarRenderer.describeSmoke(),
                        ua.zentix.incoming.client.fx.layer.FxLayer.describeTiming());
                Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), c -> {});
                wait = 2;
            }
            stage++;
            return;
        }
        look(false);
        command("tick unfreeze");
        stage = -1;
        next++;
    }
}
