package ua.zentix.incoming.nuclear.world;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.compat.FarPicture;
import ua.zentix.incoming.gametest.RuinBackgroundGameTests;
import ua.zentix.incoming.gametest.StrikeGameTests;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.util.RegionFiles;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** A burst nobody saw coming over land nobody holds: the far picture gets its ruins with the wave, as after a flight, never the houses scorched and whole. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SuddenFarGameTests {
    private static final TicketType<ChunkPos> HELD = TicketType.create("incoming_test_sudden", Comparator.comparingLong(ChunkPos::toLong));
    private static final int GROUND = 64, LAND = 8, LOOKED = 3, WAVE = 200;

    private SuddenFarGameTests() {}

    @GameTest(template = "range", timeoutTicks = 3000, batch = "nuke_sudden_far", skyAccess = true, manualOnly = true)
    public static void farRuinsComeWithTheWave(GameTestHelper h) {
        run(h, 31000, false, -1);
    }

    /** The only player with a far picture is away while the wave passes and comes back before the zone is planned: plans made after that reach them too. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "nuke_sudden_far_back", skyAccess = true, manualOnly = true)
    public static void whoComesBackBeforeThePlansIsTold(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos t = PrepUnloadGameTests.site(h, 37000);
        // nobody has been there yet: Voxy has no picture of it, so none is made for its sake
        ChunkPos unmade = new ChunkPos(t.x + LOOKED + RuinPlanner.REACH + 1, t.z);
        long made = taken(level);
        for (ChunkPos c : ChunkPos.rangeClosed(t, LAND).toList()) if (!c.equals(unmade)) RegionFiles.write(level, c, ChunkSerializer.write(level, RuinSettleGameTests.fixture(level, c, GROUND)));
        List<ChunkPos> looked = ChunkPos.rangeClosed(t, LOOKED).toList();
        Came came = new Came(h, t);
        int[] stage = {0};
        long[] paced = {0}, since = {0};
        h.onEachTick(() -> {
            RuinBackgroundGameTests.gamePace(paced);
            long now = level.getGameTime();
            NuclearEvents events = NuclearEvents.get(level);
            switch (stage[0]) {
                case 0 -> {
                    came.in();
                    since[0] = now;
                    stage[0] = -1;
                }
                case -1 -> {
                    if (now < since[0] + 3) return;
                    Detonation d = new Detonation(events.nextId(), new Vec3(t.getMiddleBlockX() + .5, GROUND + 1, t.getMiddleBlockZ() + .5), GROUND + 1, 1, true, now, 0, 0, 20_000, 7, .25f, false, Detonation.OLD_WAVE);
                    events.add(d, level);
                    NuclearWorld.get(level).onDetonation(level, d, null);
                    // no plan can be made till they are back
                    RuinContext ctx = NuclearWorld.get(level).ruinsIfKept(d.id());
                    h.assertTrue(ctx != null, "a burst before a far picture is not prepared");
                    ctx.jamForTest(2 * RuinWorkers.capacity());
                    came.out();
                    since[0] = now;
                    stage[0] = 1;
                }
                case 1 -> {
                    if (now < since[0] + 100) return;
                    h.assertTrue(NuclearWorld.get(level).prep().plannedChunks() == 0, "planned already: the check means nothing");
                    came.in();
                    stage[0] = 2;
                }
                case 2 -> {
                    if (now < since[0] + 130) return;
                    // by the settlement they would come too, in the game minutes later
                    h.assertTrue(!FarLods.get(level).owesNothing(came.player.getUUID()), "nobody waits for the plans still to come");
                    NuclearWorld.get(level).ruinsIfKept(events.detonations().getLast().id()).cancelTasks();
                    stage[0] = 3;
                }
                default -> {
                    long got = looked.stream().filter(c -> FarPicture.got(level.getServer(), came.player.getUUID(), c.toLong())).count();
                    h.assertTrue(now < since[0] + 700, "ruins of " + got + " chunks of " + looked.size() + " came");
                    h.assertTrue(taken(level) == made, "land was made for a player with Voxy");
                    if (got == looked.size()) h.succeed();
                }
            }
        });
    }

    /** The wave is ten seconds away: whoever can build ahead is sent the ruins of land they do not hold before it is there, so that its houses fall in pieces as after a flight. */
    @GameTest(template = "range", timeoutTicks = 1500, batch = "nuke_sudden_far_ahead", skyAccess = true, manualOnly = true)
    public static void farRuinsGoAheadOfTheWaveWithoutAFlight(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos t = PrepUnloadGameTests.site(h, 39000);
        for (ChunkPos c : ChunkPos.rangeClosed(t, LAND).toList()) RegionFiles.write(level, c, ChunkSerializer.write(level, RuinSettleGameTests.fixture(level, c, GROUND)));
        List<ChunkPos> looked = ChunkPos.rangeClosed(t, LOOKED).toList();
        Came came = new Came(h, t);
        EmbeddedChannel line = new EmbeddedChannel();
        Map<Long, S2C.RuinAhead> heard = new ConcurrentHashMap<>();
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        ObfuscationReflectionHelper.setPrivateValue(Connection.class, connection, line, "channel");
        came.player.connection = new ServerGamePacketListenerImpl(level.getServer(), connection, came.player, CommonListenerCookie.createInitial(came.player.getGameProfile(), false)) {
            @Override
            public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
                if (packet instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof S2C.RuinAhead r && r.far()) heard.putIfAbsent(ChunkPos.asLong(r.x(), r.z()), r);
            }
        };
        AheadChunks.begins(line);
        StrikeGameTests.afterTest(h, line::finishAndReleaseAll);
        int[] stage = {0};
        long[] paced = {0}, since = {0};
        Detonation[] burst = {null};
        h.onEachTick(() -> {
            RuinBackgroundGameTests.gamePace(paced);
            long now = level.getGameTime();
            if (stage[0] == 0) {
                came.in();
                since[0] = now;
                stage[0] = 1;
            } else if (stage[0] == 1 && now >= since[0] + 3) {
                NuclearEvents events = NuclearEvents.get(level);
                // in the air: a crater would hold the land under it in the world, and what the world holds is not planned from the disk
                burst[0] = new Detonation(events.nextId(), new Vec3(t.getMiddleBlockX() + .5, GROUND + 1, t.getMiddleBlockZ() + .5), GROUND + 1, 1, false, now + WAVE, 0, 0, 20_000, 7, .25f, false, Detonation.OLD_WAVE);
                events.add(burst[0], level);
                NuclearWorld.get(level).onDetonation(level, burst[0], null);
                stage[0] = 2;
            } else if (stage[0] == 2) {
                long got = looked.stream().filter(c -> heard.containsKey(c.toLong())).count();
                if (got == looked.size()) {
                    h.assertTrue(heard.values().stream().allMatch(r -> r.ticks() > 0 && r.of().strike() == S2C.RuinAhead.sudden(burst[0].id())), "told as of another strike, or late");
                    h.succeed();
                }
                h.assertTrue(now < burst[0].gameTime(), "before the wave " + got + " chunks of " + looked.size() + " were sent");
            }
        });
    }

    /** A player with a far picture, near the place, in the game or out of it; in the lists, as a real one. */
    private static final class Came {
        final ServerLevel level;
        final ServerPlayer player;
        private final Map<UUID, ServerPlayer> byId;

        Came(GameTestHelper h, ChunkPos near) {
            level = h.getLevel();
            byId = ObfuscationReflectionHelper.getPrivateValue(PlayerList.class, level.getServer().getPlayerList(), "playersByUUID");
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "came-later"));
            player.setPos(near.getMiddleBlockX() + 1500, GROUND + 40, near.getMiddleBlockZ());
            player.getStats().setValue(player, Stats.CUSTOM.get(Stats.PLAY_TIME), 100_000);
            StrikeGameTests.afterTest(h, () -> {
                out();
                NuclearStrikes.resetForTest(level);
            });
        }

        /** Never here before, on a line with LOD Server Support at both ends. */
        void given(GameTestHelper h) {
            player.getStats().setValue(player, Stats.CUSTOM.get(Stats.PLAY_TIME), 0);
            EmbeddedChannel line = new EmbeddedChannel();
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            ObfuscationReflectionHelper.setPrivateValue(Connection.class, connection, line, "channel");
            ChannelAttributes.getOrCreateCommonChannels(connection, ConnectionProtocol.PLAY).add(ResourceLocation.fromNamespaceAndPath("lss", "session_config"));
            player.connection = new ServerGamePacketListenerImpl(level.getServer(), connection, player, CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
                @Override
                public void send(Packet<?> packet, @Nullable PacketSendListener listener) {}
            };
            StrikeGameTests.afterTest(h, line::finishAndReleaseAll);
        }

        void in() {
            byId.put(player.getUUID(), player);
            level.players().add(player);
            FarPicture.hasWithoutLine(player);
        }

        void out() {
            FarPicture.forget(level.getServer(), player.getUUID());
            byId.remove(player.getUUID());
            level.players().remove(player);
        }
    }

    /** In memory at the burst and gone from it before the wave, as behind a player who jumped away: nobody planned these ruins. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "nuke_sudden_far_left", skyAccess = true, manualOnly = true)
    public static void ruinsOfChunksLeftBeforeTheWave(GameTestHelper h) {
        run(h, 33000, true, -1);
    }

    /** More plans than there is room for: those the far picture has had are let go for the next, and the world gets the same ruins from the settlement. */
    @GameTest(template = "range", timeoutTicks = 9000, batch = "nuke_sudden_far_room", skyAccess = true, manualOnly = true)
    public static void usedPlansMakeRoom(GameTestHelper h) {
        run(h, 43000, false, 20_000);
    }

    /** Struck while nobody was there and written to the disk since: who comes later is told of it, and once. */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "nuke_sudden_far_later", skyAccess = true, manualOnly = true)
    public static void whoComesLaterIsTold(GameTestHelper h) {
        later(h, 35000, false);
    }

    /** One new to the world, whom LOD Server Support gives the land as it lay on the disk before the ruins: told as well, or the city stands whole for them alone. */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "nuke_sudden_far_new", skyAccess = true, manualOnly = true)
    public static void whoIsNewAndGivenTheLandIsTold(GameTestHelper h) {
        later(h, 45000, true);
    }

    private static void later(GameTestHelper h, int away, boolean fresh) {
        ServerLevel level = h.getLevel();
        ChunkPos t = PrepUnloadGameTests.site(h, away);
        for (ChunkPos c : ChunkPos.rangeClosed(t, LAND).toList()) RegionFiles.write(level, c, ChunkSerializer.write(level, RuinSettleGameTests.fixture(level, c, GROUND)));
        List<ChunkPos> looked = ChunkPos.rangeClosed(t, LOOKED).toList();
        Vec3 burst = new Vec3(t.getMiddleBlockX() + .5, GROUND + 1, t.getMiddleBlockZ() + .5);
        NuclearEvents events = NuclearEvents.get(level);
        Detonation d = new Detonation(events.nextId(), burst, GROUND + 1, 1, true, level.getGameTime() - 2000, 0, 0, 20_000, 7, .25f, false, Detonation.OLD_WAVE);
        events.add(d, level);
        Came came = new Came(h, t);
        if (fresh) came.given(h);
        int[] stage = {0};
        long[] paced = {0}, since = {0};
        h.onEachTick(() -> {
            RuinBackgroundGameTests.gamePace(paced);
            long now = level.getGameTime();
            if (stage[0] == 0) {
                if (!NuclearWorld.get(level).settling(level).isEmpty()) return;
                came.in();
                since[0] = now;
                stage[0] = 1;
                return;
            }
            long got = looked.stream().filter(c -> FarPicture.got(level.getServer(), came.player.getUUID(), c.toLong())).count();
            if (stage[0] == 1) {
                h.assertTrue(now < since[0] + 400, "ruins of " + got + " chunks of " + looked.size() + " were told to a player who came later");
                FarPicture.sent(came.player);
                if (got < looked.size() || now < since[0] + 200) return;
                // they leave the game and come back
                came.out();
                since[0] = now;
                stage[0] = 2;
            } else if (stage[0] == 2 && now > since[0] + 40) {
                came.in();
                stage[0] = 3;
            } else if (stage[0] == 3 && now > since[0] + 200) {
                h.assertTrue(got == 0, got + " chunks were told a second time");
                h.succeed();
            }
        });
    }

    /** The same, and before the chunks are read for them somebody else walks in and loads them: the ruins were written long ago, so nothing in the world tells of them any more. */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "nuke_sudden_far_walked", skyAccess = true, manualOnly = true)
    public static void whoComesLaterIsToldOfChunksLoadedMeanwhile(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos t = PrepUnloadGameTests.site(h, 47000);
        for (ChunkPos c : ChunkPos.rangeClosed(t, LAND).toList()) RegionFiles.write(level, c, ChunkSerializer.write(level, RuinSettleGameTests.fixture(level, c, GROUND)));
        List<ChunkPos> looked = ChunkPos.rangeClosed(t, LOOKED).toList();
        NuclearEvents events = NuclearEvents.get(level);
        Detonation d = new Detonation(events.nextId(), new Vec3(t.getMiddleBlockX() + .5, GROUND + 1, t.getMiddleBlockZ() + .5), GROUND + 1, 1, true, level.getGameTime() - 2000, 0, 0, 20_000, 7, .25f, false, Detonation.OLD_WAVE);
        events.add(d, level);
        Came came = new Came(h, t);
        List<ChunkPos> walked = new ArrayList<>();
        StrikeGameTests.afterTest(h, () -> walked.forEach(c -> level.getChunkSource().removeRegionTicket(HELD, c, 0, c)));
        int[] stage = {0};
        long[] paced = {0}, since = {0};
        h.onEachTick(() -> {
            RuinBackgroundGameTests.gamePace(paced);
            long now = level.getGameTime();
            if (stage[0] == 0) {
                if (!NuclearWorld.get(level).settling(level).isEmpty()) return;
                h.assertTrue(looked.stream().noneMatch(c -> FarLods.inWorld(level, c.toLong())), "the land is in the world still");
                came.in();
                stage[0] = 1;
                return;
            }
            UUID id = came.player.getUUID();
            if (stage[0] == 1) {
                looked.stream().filter(c -> FarLods.get(level).waitsFor(id, c.toLong())).forEach(walked::add);
                h.assertTrue(looked.stream().noneMatch(c -> FarPicture.got(level.getServer(), id, c.toLong())), "read before anybody could load them: the check means nothing");
                if (walked.isEmpty()) return;
                for (ChunkPos c : walked) {
                    level.getChunkSource().addRegionTicket(HELD, c, 0, c);
                    level.getChunk(c.x, c.z);
                }
                since[0] = now;
                stage[0] = 2;
                return;
            }
            long got = looked.stream().filter(c -> FarPicture.got(level.getServer(), id, c.toLong())).count();
            if (got == looked.size()) h.succeed();
            h.assertTrue(now < since[0] + 300, "ruins of " + got + " chunks of " + looked.size() + " were told, " + walked.size() + " of them loaded meanwhile");
        });
    }

    /** Who was away when the wave came is given the planned ruins before the lamps and soot of all the land, which wait by the thousand in the order of what one looks at. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "nuke_sudden_far_first", skyAccess = true, manualOnly = true)
    public static void ruinsForWhoComesLaterDoNotWaitBehindLamps(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos t = PrepUnloadGameTests.site(h, 49000);
        for (ChunkPos c : ChunkPos.rangeClosed(t, LAND).toList()) RegionFiles.write(level, c, ChunkSerializer.write(level, RuinSettleGameTests.fixture(level, c, GROUND)));
        List<ChunkPos> looked = ChunkPos.rangeClosed(t, LOOKED).toList();
        Came came = new Came(h, t);
        int[] stage = {0};
        long[] paced = {0}, since = {0};
        h.onEachTick(() -> {
            RuinBackgroundGameTests.gamePace(paced);
            long now = level.getGameTime();
            NuclearWorld nuclear = NuclearWorld.get(level);
            if (stage[0] == 0) {
                came.in();
                since[0] = now;
                stage[0] = 1;
            } else if (stage[0] == 1 && now >= since[0] + 3) {
                Detonation d = new Detonation(NuclearEvents.get(level).nextId(), new Vec3(t.getMiddleBlockX() + .5, GROUND + 1, t.getMiddleBlockZ() + .5), GROUND + 1, 1, false, now + 2 * WAVE, 0, 0, 20_000, 7, .25f, false, Detonation.OLD_WAVE);
                NuclearEvents.get(level).add(d, level);
                nuclear.onDetonation(level, d, null);
                stage[0] = 2;
            } else if (stage[0] == 2) {
                Detonation d = NuclearEvents.get(level).detonations().getLast();
                h.assertTrue(now < d.gameTime(), "not planned before the wave: the check means nothing");
                if (!looked.stream().allMatch(c -> nuclear.prep().hasRuins(d.id(), c.toLong(), nuclear.scars()))) return;
                came.out();
                stage[0] = 3;
            } else if (stage[0] == 3) {
                Detonation d = NuclearEvents.get(level).detonations().getLast();
                if (now < looked.stream().mapToLong(c -> ScarQueue.due(d, c)).max().orElseThrow() + 20) return;
                came.in();
                since[0] = now;
                stage[0] = 4;
            } else if (stage[0] == 4) {
                // the server knows of their far picture from the next tick on
                if (now == since[0]) return;
                // where the player looks, the burst lies aside
                ChunkPos eye = came.player.chunkPosition();
                for (int x = -40; x <= 40; x++) for (int z = 20; z < 120; z++) FarLods.request(level, ChunkPos.asLong(eye.x + x, eye.z + z), false);
                h.assertTrue(FarLods.get(level).stats()[7] > 7000, "nothing stands in the way: " + FarLods.get(level).stats()[7] + " chunks wait");
                since[0] = now;
                stage[0] = 5;
            } else {
                long got = looked.stream().filter(c -> FarPicture.got(level.getServer(), came.player.getUUID(), c.toLong())).count();
                h.assertTrue(now < since[0] + 150, "ruins of " + got + " chunks of " + looked.size() + " came");
                if (got == looked.size()) h.succeed();
            }
        });
    }

    /** At the edge of somebody's view a chunk's ruins wait for its neighbours. Another mod writes it into a far picture as it lies on the disk, and the player gets it back with the ruins, not as it stands. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "nuke_sudden_far_edge", skyAccess = true, manualOnly = true)
    public static void unwrittenRuinsAreNotToldAsTheChunkStands(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var chunks = level.getChunkSource();
        ChunkPos t = PrepUnloadGameTests.site(h, 51000);
        for (ChunkPos c : ChunkPos.rangeClosed(t, LAND).toList()) {
            LevelChunk chunk = RuinSettleGameTests.fixture(level, c, GROUND);
            // what goes through the world so near the border needs the next chunk
            if (c.equals(t)) chunk.getSection(chunk.getSectionIndex(GROUND + 1)).setBlockState(0, GROUND + 1 & 15, 4, Blocks.CHEST.defaultBlockState(), false);
            RegionFiles.write(level, c, ChunkSerializer.write(level, chunk));
        }
        Came came = new Came(h, t);
        int[] stage = {0};
        long[] paced = {0}, since = {0};
        // held alone: until the wave is there nothing loads the land round it
        chunks.addRegionTicket(HELD, t, 0, t);
        StrikeGameTests.afterTest(h, () -> chunks.removeRegionTicket(HELD, t, 0, t));
        h.onEachTick(() -> {
            RuinBackgroundGameTests.gamePace(paced);
            long now = level.getGameTime(), chunk = t.toLong();
            if (stage[0] == 0) {
                came.in();
                since[0] = now;
                stage[0] = 1;
            } else if (stage[0] == 1 && now >= since[0] + 3 && chunks.getChunkNow(t.x, t.z) != null) {
                NuclearEvents events = NuclearEvents.get(level);
                Detonation d = new Detonation(events.nextId(), new Vec3(t.getMiddleBlockX() + 160.5, GROUND + 1, t.getMiddleBlockZ() + .5), GROUND + 1, 1, true, now + 2 * WAVE, 0, 0, 20_000, 7, .25f, false, Detonation.OLD_WAVE);
                events.add(d, level);
                NuclearWorld.get(level).onDetonation(level, d, null);
                stage[0] = 2;
            } else if (stage[0] == 2) {
                NuclearWorld nuclear = NuclearWorld.get(level);
                Detonation d = NuclearEvents.get(level).detonations().getLast();
                h.assertTrue(now < d.gameTime() + 400, "no moment with the wave there, the ruins planned and not written");
                RuinContext ctx = nuclear.ruinsIfKept(d.id());
                if (ScarQueue.due(d, t) > now || ctx == null || !nuclear.scars().queued(chunk, d) || nuclear.scars().planned(ctx, d, chunk) == null) return;
                BlockPos pane = new BlockPos(t.getMinBlockX() + 8, GROUND + 2, t.getMinBlockZ() + 5);
                h.assertTrue(chunks.getChunkNow(t.x, t.z).getBlockState(pane).is(Blocks.GLASS), "written already: the check means nothing");
                FarPicture.sent(came.player);
                FarPicture.overwritten(came.player, chunk);
                LevelChunkSection copy = FarPicture.waiting(came.player, chunk, pane.getY() >> 4);
                h.assertTrue(copy != null, "nothing was sent in place of what was overwritten");
                h.assertTrue(!copy.getBlockState(pane.getX() & 15, pane.getY() & 15, pane.getZ() & 15).is(Blocks.GLASS), "the chunk went with its glass whole");
                // an operator's clear throws the plans away, and the ruins are owed still
                NuclearStrikes.clear(level);
                h.assertTrue(nuclear.scars().queued(chunk), "its ruins were forgotten with the clear: the check means nothing");
                FarPicture.sent(came.player);
                FarPicture.overwritten(came.player, chunk);
                copy = FarPicture.waiting(came.player, chunk, pane.getY() >> 4);
                h.assertTrue(copy == null || !copy.getBlockState(pane.getX() & 15, pane.getY() & 15, pane.getZ() & 15).is(Blocks.GLASS), "after a clear the chunk went with its glass whole");
                h.succeed();
            }
        });
    }

    private static void run(GameTestHelper h, int away, boolean left, long room) {
        ServerLevel level = h.getLevel();
        ChunkPos t = PrepUnloadGameTests.site(h, away);
        for (ChunkPos c : ChunkPos.rangeClosed(t, LAND).toList()) RegionFiles.write(level, c, ChunkSerializer.write(level, RuinSettleGameTests.fixture(level, c, GROUND)));
        List<ChunkPos> looked = ChunkPos.rangeClosed(t, LOOKED).toList();
        var chunks = level.getChunkSource();
        NuclearPrep prep = NuclearWorld.get(level).prep();
        prep.landedCapForTest(room);
        /* By chunk: whether the last copy it went with has its wall of glass still. */
        Long2BooleanOpenHashMap whole = new Long2BooleanOpenHashMap();
        int[] scorched = {0}, stage = {0};
        long[] paced = {0};
        DhUpdates.testSink(level, (l, chunk) -> {
            ChunkPos c = chunk.getPos();
            if (stage[0] < 2 || c.getChessboardDistance(t) > LOOKED) return;
            boolean stands = stands(chunk);
            if (stands) scorched[0]++;
            whole.put(c.toLong(), stands);
        });
        FarLods.testViewer(level, t);
        StrikeGameTests.afterTest(h, () -> {
            prep.landedCapForTest(-1);
            for (ChunkPos c : looked) chunks.removeRegionTicket(HELD, c, 0, c);
            DhUpdates.testSink(level, null);
            FarLods.testViewer(level, null);
            NuclearStrikes.resetForTest(level);
        });
        if (left) for (ChunkPos c : looked) chunks.addRegionTicket(HELD, c, 0, c);
        long[] last = {0}, most = {0};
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
            } else if (room >= 0) {
                most[0] = Math.max(most[0], prep.planBytes());
                h.assertTrue(scorched[0] == 0, scorched[0] + " copies with the houses still whole went to the far picture");
                h.assertTrue(now < last[0] + 7000, "ruins of " + whole.size() + " chunks of " + looked.size() + " came, plans " + prep.planBytes() + " bytes, settling " + NuclearWorld.get(level).settling(level));
                if (whole.size() < looked.size() || !NuclearWorld.get(level).settling(level).isEmpty()) return;
                h.assertTrue(most[0] > room && prep.planBytes() <= room, "the plans never filled the room, or hold it: at most " + most[0] + " bytes, now " + prep.planBytes());
                for (ChunkPos c : looked) h.assertTrue(!stands(FarLods.savedCopy(level, c.toLong()).join()), "the saved world has the house of " + c + " still");
                h.succeed();
            } else if (now > last[0] + 200) {
                h.assertTrue(scorched[0] == 0, scorched[0] + " copies with the houses still whole went to the far picture");
                h.assertTrue(whole.size() == looked.size(), "ruins of " + whole.size() + " chunks of " + looked.size() + " came within ten seconds of the wave, not " + looked.stream().filter(c -> !whole.containsKey(c.toLong())).toList() + " round " + t);
                h.succeed();
            }
        });
    }

    /** Squares of land ever asked to be made for the far picture. */
    private static long taken(ServerLevel level) {
        long[] zone = FarLods.get(level).zoneStats();
        return zone[0] + zone[2] + zone[5];
    }

    private static boolean stands(ChunkAccess chunk) {
        for (int z = 4; z < 12; z++) if (chunk.getSection(chunk.getSectionIndex(GROUND + 2)).getBlockState(8, GROUND + 2 & 15, z).is(Blocks.GLASS)) return true;
        return false;
    }
}
