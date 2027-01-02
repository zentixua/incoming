package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.gametest.RuinBackgroundGameTests;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.rig.LineProbe;
import ua.zentix.incoming.util.RegionFiles;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** One burst leaves the same ruins however it came: after a missile's flight, in which they were worked out, or at once. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SameRuinsGameTests {
    private static final TicketType<ChunkPos> HELD = TicketType.create("incoming_test_same", Comparator.comparingLong(ChunkPos::toLong));
    /** Of the city, of what is held in the world as by a player, chunks. */
    private static final int CITY = 9, NEAR = 4;

    /** The crater with its rim, blocks: its ragged edge and its glass are each burst's own dice. */
    private static final int CRATER = 12;

    private SameRuinsGameTests() {}

    @GameTest(template = "range", timeoutTicks = 20000, batch = "nuke_same_ruins", skyAccess = true, manualOnly = true)
    public static void aFlightChangesNothingInTheRuins(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var chunks = level.getChunkSource();
        ChunkPos t = PrepUnloadGameTests.site(h, 41000);
        List<ChunkPos> city = ChunkPos.rangeClosed(t, CITY).toList(), near = ChunkPos.rangeClosed(new ChunkPos(t.x + 3, t.z), NEAR).toList();
        Map<ChunkPos, CompoundTag> whole = new HashMap<>();
        for (ChunkPos c : city) whole.put(c, ChunkSerializer.write(level, LineProbe.chunk(level, c)));
        var config = IncomingConfig.SERVER;
        double scale = config.nukeEffectsScale.get();
        boolean fires = config.nukeFires.get();
        // a fire takes what it likes
        config.nukeFires.set(false);
        config.nukeEffectsScale.set(.1);
        StrikeGameTests.afterTest(h, () -> {
            NuclearWorld.get(level).prep().landedCapForTest(-1);
            config.nukeFires.set(fires);
            config.nukeEffectsScale.set(scale);
            for (ChunkPos c : near) chunks.removeRegionTicket(HELD, c, 0, c);
            DhUpdates.testSink(level, null);
            FarLods.testViewer(level, null);
            NuclearStrikes.resetForTest(level);
        });
        // a plan is used by the wave and not before, however little room there is for it
        NuclearWorld.get(level).prep().landedCapForTest(20_000);
        LongOpenHashSet planned = new LongOpenHashSet();
        // somebody has a far picture
        DhUpdates.testSink(level, (l, c) -> {});
        FarLods.testViewer(level, t);
        Map<ChunkPos, BlockState[]> flown = new HashMap<>();
        Vec3 target = new Vec3(t.getMiddleBlockX() + .5, 61, t.getMiddleBlockZ() + .5);
        int[] stage = {0}, round = {0}, looked = {0};
        long[] paced = {0};
        List<CompletableFuture<ChunkAccess>> read = new ArrayList<>();
        h.onEachTick(() -> {
            RuinBackgroundGameTests.gamePace(paced);
            NuclearEvents events = NuclearEvents.get(level);
            switch (stage[0]) {
                case 0 -> {
                    for (ChunkPos c : city) if (chunks.chunkMap.getVisibleChunkIfPresent(c.toLong()) != null || chunks.chunkMap.pendingUnloads.containsKey(c.toLong())) return;
                    for (ChunkPos c : city) RegionFiles.write(level, c, whole.get(c).copy());
                    for (ChunkPos c : near) chunks.addRegionTicket(HELD, c, 0, c);
                    stage[0]++;
                }
                case 1 -> {
                    for (ChunkPos c : near) if (chunks.getChunkNow(c.x, c.z) == null) return;
                    if (round[0] == 0) NuclearStrikes.launch(level, target, false, 15, false, null, null, 600, 0, null);
                    else NuclearStrikes.detonateNow(level, target, 15, false, null, null);
                    stage[0]++;
                }
                case 2 -> {
                    if (round[0] == 0) {
                        var scars = NuclearWorld.get(level).scars();
                        if (events.detonations().isEmpty()) for (ChunkPos c : city) if (NuclearWorld.get(level).prep().planReady(c.toLong())) planned.add(c.toLong());
                        for (var d : events.detonations()) for (ChunkPos c : city) {
                            if (near.contains(c) || !planned.contains(c.toLong()) || ScarQueue.due(d, c) < level.getGameTime()) continue;
                            looked[0]++;
                            h.assertTrue(scars.pendingPlan(d.id(), c.toLong()), "the plan of " + c + " went before the wave");
                        }
                    }
                    if (!events.scheduled().isEmpty() || events.detonations().isEmpty() || !NuclearWorld.get(level).settling(level).isEmpty() || !NuclearWorld.get(level).prep().idle()) return;
                    for (ChunkPos c : near) chunks.removeRegionTicket(HELD, c, 0, c);
                    stage[0]++;
                }
                case 3 -> {
                    for (ChunkPos c : city) if (chunks.chunkMap.getVisibleChunkIfPresent(c.toLong()) != null || chunks.chunkMap.pendingUnloads.containsKey(c.toLong())) return;
                    for (ChunkPos c : city) read.add(FarLods.savedCopy(level, c.toLong()));
                    stage[0]++;
                }
                default -> {
                    if (!read.stream().allMatch(CompletableFuture::isDone)) return;
                    int differ = 0, in = 0, fell = 0;
                    String first = "";
                    for (int i = 0; i < city.size(); i++) {
                        ChunkPos c = city.get(i);
                        BlockState[] now = blocks(read.get(i).join());
                        if (round[0] == 0) {
                            flown.put(c, now);
                            continue;
                        }
                        BlockState[] then = flown.get(c), stood = blocks(LineProbe.chunk(level, c));
                        int here = 0;
                        for (int b = 0; b < now.length; b++) {
                            if (then[b].isAir() && !stood[b].isAir()) fell++;
                            if (now[b] == then[b] || Math.hypot(c.getBlockX(b & 15) + .5 - target.x, c.getBlockZ(b >> 4 & 15) + .5 - target.z) < CRATER) continue;
                            if (differ++ == 0) first = c.getBlockAt(b & 15, level.getMinBuildHeight() + (b >> 8), b >> 4 & 15) + ": " + then[b] + " after a flight, " + now[b] + " without";
                            here++;
                        }
                        if (here > 0) in++;
                    }
                    if (round[0]++ == 0) {
                        read.clear();
                        NuclearStrikes.resetForTest(level);
                        stage[0] = 0;
                        return;
                    }
                    h.assertTrue(looked[0] > 0, "no plan was there for the wave");
                    Incoming.LOG.info("SAME RUINS: {} blocks differ in {} chunks of {}; {} blocks gone", differ, in, city.size(), fell);
                    h.assertTrue(fell > 100_000, "the city was hardly hit: " + fell + " blocks gone");
                    h.assertTrue(differ == 0, differ + " blocks in " + in + " chunks differ, the first " + first);
                    h.succeed();
                }
            }
        });
    }

    private static BlockState[] blocks(ChunkAccess chunk) {
        BlockState[] all = new BlockState[chunk.getSectionsCount() * 4096];
        for (int i = 0; i < all.length; i++) all[i] = chunk.getSection(i >> 12).getBlockState(i & 15, i >> 8 & 15, i >> 4 & 15);
        return all;
    }
}
