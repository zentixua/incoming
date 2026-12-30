package ua.zentix.incoming.nuclear.radiation;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.WorkClock;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.NuclearWarhead;
import ua.zentix.incoming.nuclear.flash.FlashChar;
import ua.zentix.incoming.nuclear.flash.FlashMarks;
import ua.zentix.incoming.nuclear.world.BlastBody;
import ua.zentix.incoming.nuclear.world.NuclearWorld;
import ua.zentix.incoming.nuclear.world.NukeSeen;
import ua.zentix.incoming.nuclear.world.RuinSettleScaleGameTests;
import ua.zentix.incoming.registry.ModAttachments;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.DoubleSupplier;

/**
 * What a burst's bodies cost the server thread. Bench, log only, runs only alone ({@code -PgametestOnly=nuke_bodies_cost}): 1000 mobs in a town's streets and
 * houses; each step of the flash, the wave and the fallout by itself, in µs a body, with its garbage and a digest of what it gives. A faster step must keep
 * the digest.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BodiesCostGameTests {
    private static final int MOBS = 1000, SIDE = 4;

    private BodiesCostGameTests() {}

    @GameTest(template = "range", batch = "nuke_bodies_cost", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void bodiesCost(GameTestHelper h) {
        if (!System.getProperty("incoming.gametest.only", "").equals("nuke_bodies_cost")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        ChunkPos mid = new ChunkPos(80_000, 60_000);
        for (int x = -SIDE - 2; x <= SIDE + 2; x++) for (int z = -SIDE - 2; z <= SIDE + 2; z++) {
            ChunkPos pos = new ChunkPos(mid.x + x, mid.z + z);
            ua.zentix.incoming.util.RegionFiles.write(level, pos, net.minecraft.world.level.chunk.storage.ChunkSerializer.write(level,
                    RuinSettleScaleGameTests.building(level, pos, new ChunkPos(x, z), 6)));
        }
        if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
        for (int x = -SIDE - 2; x <= SIDE + 2; x++) for (int z = -SIDE - 2; z <= SIDE + 2; z++) {
            level.setChunkForced(mid.x + x, mid.z + z, true);
            level.getChunk(mid.x + x, mid.z + z);
        }
        List<Mob> mobs = new ArrayList<>();
        StrikeGameTests.afterTest(h, () -> {
            mobs.forEach(Mob::discard);
            for (int x = -SIDE - 2; x <= SIDE + 2; x++) for (int z = -SIDE - 2; z <= SIDE + 2; z++) level.setChunkForced(mid.x + x, mid.z + z, false);
            NuclearStrikes.resetForTest(level);
        });
        java.util.Random random = new java.util.Random(5);
        h.runAtTickTime(h.getTick() + 40, () -> {
            for (int i = 0; i < MOBS; i++) {
                int x = mid.getMinBlockX() + random.nextInt(-SIDE * 16, SIDE * 16 + 16), z = mid.getMinBlockZ() + random.nextInt(-SIDE * 16, SIDE * 16 + 16);
                // half on a street, half on a ground floor beside the core
                if (i % 2 == 0) x &= ~7;
                else {
                    x = (x & ~7) + 2;
                    z = (z & ~7) + 4;
                }
                Mob mob = (i % 4 < 2 ? EntityType.VILLAGER : EntityType.COW).create(level);
                mob.setUUID(new UUID(77, i));
                mob.moveTo(x + 0.5, 65, z + 0.5, i * 37 % 360, 0);
                mob.setNoAi(true);
                mob.setNoGravity(true);
                level.addFreshEntity(mob);
                mobs.add(mob);
            }
        });
        h.runAtTickTime(h.getTick() + 80, () -> {
            measure(level, mid, mobs);
            h.succeed();
        });
    }

    private static Detonation burst(ServerLevel level, int id, Vec3 at, double kt, long age) {
        return new Detonation(id, at, 65, kt, true, level.getGameTime() - age, 0, 6, 20_000, 7, 1f, true, 0.35f, 6000, true);
    }

    private static void measure(ServerLevel level, ChunkPos mid, List<Mob> mobs) {
        double cx = mid.getMiddleBlockX(), cz = mid.getMiddleBlockZ();
        NuclearEvents events = NuclearEvents.get(level);
        // the state of the world's clocks is the run's own: a fixed one for the digests
        level.getServer().getWorldData().overworldData().setGameTime(1_000_000);
        Detonation flash = burst(level, 900, new Vec3(cx - 1500, 65, cz + 40), 15, 0);
        run("flash: the ball seen", mobs.size(), () -> {
            double s = 0;
            for (Mob m : mobs) s = s * 31 % 1e9 + NuclearWarhead.seenShare(level, flash, m);
            return s;
        });
        run("flash: shielding of the prompt dose", mobs.size(), () -> {
            double s = 0;
            for (Mob m : mobs) s = s * 31 % 1e9 + Shielding.prompt(level, m.getEyePosition(), flash.burst());
            return s;
        });
        run("flash: the whole exposure", mobs.size(), () -> {
            clean(mobs);
            double s = 0;
            for (Mob m : mobs) NuclearWarhead.expose(level, flash, m, null);
            for (Mob m : mobs) s = s * 31 % 1e9 + RadiationTicker.dose(m).doseGy() + m.getHealth();
            return s;
        });
        clean(mobs);
        run("wave: the wound", mobs.size(), () -> {
            double s = 0;
            for (Mob m : mobs) {
                BlastBody.Wound w = BlastBody.wound(level, flash, m, null);
                s = s * 31 % 1e9 + (w == null ? 0 : w.death() + w.injury() + w.throwSpeed());
            }
            return s;
        });
        run("fallout: walls and roof", mobs.size(), () -> {
            double s = 0;
            for (Mob m : mobs) s = s * 31 % 1e9 + Shielding.fallout(level, RadiationTicker.middle(m));
            return s;
        });
        int[] faces = new int[2000];
        for (int i = 0; i < faces.length; i++) faces[i] = FlashChar.mark(FlashChar.key(i, 64 + (i >> 8), i >> 4, net.minecraft.core.Direction.UP), 3, i);
        FlashMarks marks = FlashMarks.EMPTY.withChars(1, 0, faces);
        run("scorch: a block changes in a chunk of 2000 charred faces", 1, () -> {
            double s = 0;
            for (int k = 0; k < 1000; k++) s += marks.prunedAt(k & 15, 64 + (k & 7), 3, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()).layers().size();
            return s;
        }, 1000);
        List<ServerPlayer> players = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ServerPlayer p = new FakePlayer(level, new GameProfile(new UUID(9, i), "p" + i));
            p.moveTo(mobs.get(i).position());
            players.add(p);
        }
        for (int count : new int[]{0, 1, 5}) {
            NuclearStrikes.resetForTest(level);
            List<Detonation> list = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                Detonation d = burst(level, 910 + i, new Vec3(cx - 2500 - 700 * i, 65, cz + 30 * i), 15, 72_000 + 1000L * i);
                events.add(d, level);
                list.add(d);
            }
            events.endShows(level);
            String with = " with " + count + " bursts an hour old";
            WorkClock clock = WorkClock.counting(1);
            run("fallout: a pass over the mobs" + with, mobs.size(), () -> {
                clean(mobs);
                long now = level.getGameTime();
                for (Mob m : mobs) m.setData(ModAttachments.NUKE_SEEN, NukeSeen.NONE.withFallout(now - 200, 0));
                clock.start(1L << 40);
                new MobFallout().work(level, events.falloutSources(), clock);
                double s = 0;
                for (Mob m : mobs) s = s * 31 % 1e9 + RadiationTicker.dose(m).doseGy() * 1e6;
                return s;
            });
            run("fallout: a second of 10 players" + with, 10, () -> {
                double s = 0;
                for (ServerPlayer p : players) p.removeData(ModAttachments.RADIATION);
                for (int k = 0; k < 20; k++) RadiationTicker.step(level, events, players, events.detonations(), events.groundFields());
                // the clocks stand within the tick: no dose, but the rate at each place
                for (ServerPlayer p : players) s = s * 31 % 1e9 + RadiationTicker.dose(p).rate();
                return s;
            }, 20);
            run("every tick: clocks, shows, impacts" + with, 1, () -> {
                double s = 0;
                for (int k = 0; k < 2000; k++) {
                    s += events.endShows(level).size() + (NuclearStrikes.frontCrossing(level) ? 1 : 0);
                    events.settleImpacts(d -> false);
                }
                return s;
            }, 2000);
            run("a mob enters the world" + with, mobs.size(), () -> {
                for (Mob m : mobs) NuclearWorld.get(level).onEntityJoin(level, m, true);
                return 0;
            });
            run("save" + with, 1, () -> events.save(new CompoundTag(), level.registryAccess()).sizeInBytes());
        }
    }

    private static void clean(List<Mob> mobs) {
        for (Mob m : mobs) {
            m.removeData(ModAttachments.NUKE_SEEN);
            m.removeData(ModAttachments.RADIATION);
            m.removeData(ModAttachments.BODY_CLOCK);
            m.removeAllEffects();
            m.invulnerableTime = 0;
            m.setHealth(m.getMaxHealth());
        }
    }

    private static void run(String what, int bodies, DoubleSupplier step) {
        run(what, bodies, step, 1);
    }

    private static void run(String what, int bodies, DoubleSupplier step, int times) {
        var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        double digest = 0;
        int warm = 15, runs = 9;
        double[] us = new double[runs];
        long bytes = 0;
        for (int i = 0; i < warm + runs; i++) {
            long b = threads.getCurrentThreadAllocatedBytes(), t = System.nanoTime();
            digest = step.getAsDouble();
            t = System.nanoTime() - t;
            b = threads.getCurrentThreadAllocatedBytes() - b;
            if (i < warm) continue;
            us[i - warm] = t / 1e3 / bodies / times;
            bytes += b;
        }
        java.util.Arrays.sort(us);
        Incoming.LOG.info("BODIESCOST {}: {} us each (least {}, most {}), garbage {} B, digest {}", what, String.format(Locale.ROOT, "%.2f", us[runs / 2]),
                String.format(Locale.ROOT, "%.2f", us[0]), String.format(Locale.ROOT, "%.2f", us[runs - 1]), bytes / runs / bodies / times, Double.toHexString(digest));
    }
}
