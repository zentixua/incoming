package ua.zentix.incoming.nuclear.world;

import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.compat.FarPicture;
import ua.zentix.incoming.gametest.RuinBackgroundGameTests;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.util.RegionFiles;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A burst nobody saw coming over land nobody holds: the far picture gets its ruins with the wave, as after a flight, never the houses scorched and whole. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SuddenFarGameTests {
    private static final TicketType<ChunkPos> HELD = TicketType.create("incoming_test_sudden", Comparator.comparingLong(ChunkPos::toLong));
    private static final int GROUND = 64, LAND = 8, LOOKED = 3, WAVE = 200;

    private SuddenFarGameTests() {}

    @GameTest(template = "range", timeoutTicks = 3000, batch = "nuke_sudden_far", skyAccess = true, manualOnly = true)
    public static void farRuinsComeWithTheWave(GameTestHelper h) {
        run(h, 31000, false);
    }

    /** In memory at the burst and gone from it before the wave, as behind a player who jumped away: nobody planned these ruins. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "nuke_sudden_far_left", skyAccess = true, manualOnly = true)
    public static void ruinsOfChunksLeftBeforeTheWave(GameTestHelper h) {
        run(h, 33000, true);
    }

    /** Struck while nobody was there and written to the disk since: who comes later is told of it, and once. */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "nuke_sudden_far_later", skyAccess = true, manualOnly = true)
    public static void whoComesLaterIsTold(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos t = PrepUnloadGameTests.site(h, 35000);
        for (ChunkPos c : ChunkPos.rangeClosed(t, LAND).toList()) RegionFiles.write(level, c, ChunkSerializer.write(level, RuinSettleGameTests.fixture(level, c, GROUND)));
        List<ChunkPos> looked = ChunkPos.rangeClosed(t, LOOKED).toList();
        Vec3 burst = new Vec3(t.getMiddleBlockX() + .5, GROUND + 1, t.getMiddleBlockZ() + .5);
        NuclearEvents events = NuclearEvents.get(level);
        Detonation d = new Detonation(events.nextId(), burst, GROUND + 1, 1, true, level.getGameTime() - 2000, 0, 0, 20_000, 7, .25f, false, Detonation.OLD_WAVE);
        events.add(d, level);
        ServerPlayer[] player = {null};
        Map<UUID, ServerPlayer> byId = ObfuscationReflectionHelper.getPrivateValue(PlayerList.class, level.getServer().getPlayerList(), "playersByUUID");
        StrikeGameTests.afterTest(h, () -> {
            if (player[0] != null) {
                FarPicture.forget(level.getServer(), player[0].getUUID());
                byId.remove(player[0].getUUID());
                level.players().remove(player[0]);
            }
            NuclearStrikes.resetForTest(level);
        });
        int[] stage = {0};
        long[] paced = {0}, since = {0};
        h.onEachTick(() -> {
            RuinBackgroundGameTests.gamePace(paced);
            long now = level.getGameTime();
            if (stage[0] == 0) {
                if (!NuclearWorld.get(level).settling(level).isEmpty()) return;
                player[0] = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "came-later"));
                // in the lists, as a real player
                byId.put(player[0].getUUID(), player[0]);
                level.players().add(player[0]);
                player[0].setPos(burst.x + 1500, GROUND + 40, burst.z);
                player[0].getStats().setValue(player[0], Stats.CUSTOM.get(Stats.PLAY_TIME), 100_000);
                FarPicture.hasWithoutLine(player[0]);
                since[0] = now;
                stage[0] = 1;
                return;
            }
            long got = looked.stream().filter(c -> FarPicture.got(level.getServer(), player[0].getUUID(), c.toLong())).count();
            if (stage[0] == 1) {
                h.assertTrue(now < since[0] + 400, "ruins of " + got + " chunks of " + looked.size() + " were told to a player who came later");
                FarPicture.sent(player[0]);
                if (got < looked.size() || now < since[0] + 200) return;
                // they leave the game and come back
                FarPicture.forget(level.getServer(), player[0].getUUID());
                since[0] = now;
                stage[0] = 2;
            } else if (stage[0] == 2 && now > since[0] + 40) {
                FarPicture.hasWithoutLine(player[0]);
                stage[0] = 3;
            } else if (stage[0] == 3 && now > since[0] + 200) {
                h.assertTrue(got == 0, got + " chunks were told a second time");
                h.succeed();
            }
        });
    }

    private static void run(GameTestHelper h, int away, boolean left) {
        ServerLevel level = h.getLevel();
        ChunkPos t = PrepUnloadGameTests.site(h, away);
        for (ChunkPos c : ChunkPos.rangeClosed(t, LAND).toList()) RegionFiles.write(level, c, ChunkSerializer.write(level, RuinSettleGameTests.fixture(level, c, GROUND)));
        List<ChunkPos> looked = ChunkPos.rangeClosed(t, LOOKED).toList();
        var chunks = level.getChunkSource();
        /* By chunk: whether the last copy it went with has its wall of glass still. */
        Long2BooleanOpenHashMap whole = new Long2BooleanOpenHashMap();
        int[] scorched = {0}, stage = {0};
        long[] paced = {0};
        DhUpdates.testSink(level, (l, chunk) -> {
            ChunkPos c = chunk.getPos();
            if (stage[0] < 2 || c.getChessboardDistance(t) > LOOKED) return;
            boolean stands = false;
            for (int z = 4; z < 12; z++) stands |= chunk.getSection(chunk.getSectionIndex(GROUND + 2)).getBlockState(8, GROUND + 2 & 15, z).is(Blocks.GLASS);
            if (stands) scorched[0]++;
            whole.put(c.toLong(), stands);
        });
        FarLods.testViewer(level, t);
        StrikeGameTests.afterTest(h, () -> {
            for (ChunkPos c : looked) chunks.removeRegionTicket(HELD, c, 0, c);
            DhUpdates.testSink(level, null);
            FarLods.testViewer(level, null);
            NuclearStrikes.resetForTest(level);
        });
        if (left) for (ChunkPos c : looked) chunks.addRegionTicket(HELD, c, 0, c);
        long[] last = {0};
        h.onEachTick(() -> {
            // disk and plans work in wall time
            RuinBackgroundGameTests.gamePace(paced);
            long now = level.getGameTime();
            if (stage[0] == 0) {
                if (left) for (ChunkPos c : looked) if (chunks.getChunkNow(c.x, c.z) == null) return;
                Vec3 burst = new Vec3(t.getMiddleBlockX() + .5, GROUND + 1, t.getMiddleBlockZ() + .5);
                // the wave sets off later than the burst is told: time for the chunks to leave
                Detonation d = new Detonation(NuclearEvents.get(level).nextId(), burst, GROUND + 1, 1, true, now + WAVE, 0, 0, 20_000, 7, .25f, false, Detonation.OLD_WAVE);
                NuclearEvents.get(level).add(d, level);
                NuclearWorld.get(level).onDetonation(level, d, null);
                last[0] = 0;
                for (ChunkPos c : looked) last[0] = Math.max(last[0], ScarQueue.due(d, c));
                stage[0] = 1;
            } else if (stage[0] == 1) {
                if (left && now == last[0] - WAVE) for (ChunkPos c : looked) chunks.removeRegionTicket(HELD, c, 0, c);
                // what leaves memory goes to the far picture as it stands: not what is asked about here
                if (now >= last[0] - 20) stage[0] = 2;
            } else if (now > last[0] + 200) {
                h.assertTrue(scorched[0] == 0, scorched[0] + " copies with the houses still whole went to the far picture");
                h.assertTrue(whole.size() == looked.size(), "ruins of " + whole.size() + " chunks of " + looked.size() + " came within ten seconds of the wave");
                h.succeed();
            }
        });
    }
}
