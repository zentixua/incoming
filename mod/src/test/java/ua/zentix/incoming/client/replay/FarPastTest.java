package ua.zentix.incoming.client.replay;

import io.netty.buffer.Unpooled;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** A replay's far land is what it was at the tick shown, whichever way that tick is come to ({@link FarPast}). */
class FarPastTest {
    private static final String WORLD = "minecraft:overworld";
    private static final long HOUSE = 7L << 27 | 3L << 47 | 15L << 56, RUINS = 8L << 27 | 3L << 47 | 15L << 56, CLEARED = 15L << 56;

    @BeforeAll
    static void game() {
        net.minecraft.SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static long[] all(long voxel) {
        long[] v = new long[FarPast.VOXELS];
        Arrays.fill(v, voxel);
        return v;
    }

    private static int number;

    private static FarPast.Change change(int x, long before, long after) {
        return new FarPast.Change(x, 4, -9, before == 0 ? null : FarPast.pack(all(before)), FarPast.pack(all(after)), ++number, false);
    }

    private static byte[] action(long journal, FarPast.Change... changes) {
        return FarPast.write(journal, WORLD, new FarPast.Names(), List.of(changes));
    }

    private static long shown(FarPast past, int x, int tick) {
        long state = past.land(WORLD).at(FarPast.key(x, 4, -9), tick);
        return past.read(FarPast.frame(state))[FarPast.number(state)][1234];
    }

    @Test
    void aSectionComesBackAsItWas() {
        Random random = new Random(5);
        for (int kinds : new int[]{1, 2, 256, 257, 4096}) {
            long[] palette = random.longs(kinds).toArray(), voxels = new long[FarPast.VOXELS];
            for (int i = 0; i < voxels.length; i++) voxels[i] = palette[i < kinds ? i : random.nextInt(kinds)];
            assertArrayEquals(voxels, FarPast.unpack(Unpooled.wrappedBuffer(FarPast.pack(voxels))), kinds + " kinds of voxels");
        }
    }

    @Test
    void theLandIsWholeBeforeTheBurstAndRuinedAfterIt(@TempDir Path temp) {
        FarPast past = new FarPast(new FarFile(temp.resolve("past.tmp")));
        past.add(100, 0, action(1, change(1, HOUSE, RUINS), change(2, HOUSE, RUINS)));
        past.add(140, 0, action(1, change(1, 0, CLEARED)));
        for (int tick : new int[]{0, 99, 5000, 100, 139, 140, 99, 0}) {
            assertEquals(tick < 100 ? HOUSE : tick < 140 ? RUINS : CLEARED, shown(past, 1, tick), "first house at " + tick);
            assertEquals(tick < 100 ? HOUSE : RUINS, shown(past, 2, tick), "second house at " + tick);
        }
        // a seek touches what changed between the two places, either way
        assertEquals(2, past.land(WORLD).between(0, 5000).size());
        assertEquals(1, past.land(WORLD).between(5000, 120).size());
        assertEquals(0, past.land(WORLD).between(100, 139).size());
        assertNull(past.land("minecraft:the_nether"));
    }

    /** The ruins of a flying missile are given to Voxy long before they are shown. */
    @Test
    void whatIsKeptOffTheScreenCountsFromWhenItIsShown(@TempDir Path temp) {
        FarPast past = new FarPast(new FarFile(temp.resolve("past.tmp")));
        past.add(100, 0, action(1, new FarPast.Change(1, 4, -9, FarPast.pack(all(HOUSE)), FarPast.pack(all(RUINS)), 1, true), new FarPast.Change(1, 4, -9, null, FarPast.pack(all(CLEARED)), 2, true),
                new FarPast.Change(2, 4, -9, FarPast.pack(all(HOUSE)), FarPast.pack(all(RUINS)), 3, true)));
        past.add(400, 0, FarPast.shown(1, it.unimi.dsi.fastutil.ints.IntArrayList.of(1)));
        past.add(430, 0, FarPast.shown(1, it.unimi.dsi.fastutil.ints.IntArrayList.of(2)));
        assertEquals(HOUSE, shown(past, 1, 399));
        assertEquals(RUINS, shown(past, 1, 400));
        assertEquals(CLEARED, shown(past, 1, 430));
        assertEquals(1, past.land(WORLD).between(399, 400).size());
        assertEquals(HOUSE, shown(past, 2, 9999), "the recording ended before the wave");
    }

    /** Another strike changed the section again, in sight, before the older ruins were let go. */
    @Test
    void anOlderChangeShownLateDoesNotCoverANewerOne(@TempDir Path temp) {
        FarPast past = new FarPast(new FarFile(temp.resolve("past.tmp")));
        past.add(100, 0, action(1, new FarPast.Change(1, 4, -9, FarPast.pack(all(HOUSE)), FarPast.pack(all(RUINS)), 1, true), new FarPast.Change(1, 4, -9, null, FarPast.pack(all(CLEARED)), 2, false)));
        past.add(100, 0, FarPast.shown(1, it.unimi.dsi.fastutil.ints.IntArrayList.of(1)));
        assertEquals(HOUSE, shown(past, 1, 99));
        assertEquals(CLEARED, shown(past, 1, 100));
        assertEquals(CLEARED, shown(past, 1, 500));
    }

    @Test
    void ofTwoRecordingsJoinedTheSecondBeginsWithItsOwnLand(@TempDir Path temp) {
        FarPast past = new FarPast(new FarFile(temp.resolve("past.tmp")));
        past.add(100, 0, action(1, change(1, HOUSE, RUINS)));
        // built anew between the recordings, struck again
        past.add(700, 600, action(2, change(1, HOUSE, CLEARED)));
        assertEquals(RUINS, shown(past, 1, 599));
        assertEquals(HOUSE, shown(past, 1, 600));
        assertEquals(CLEARED, shown(past, 1, 700));
    }

    @Test
    void theRecordingIsReadWithTheTicksItWasWrittenAt(@TempDir Path temp) throws IOException, InterruptedException {
        UUID id = UUID.randomUUID();
        Path archive = temp.resolve("replay.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry("metadata.json"));
            zip.write(("{\"uuid\":\"" + id + "\",\"chunks\":{\"a\":{\"duration\":3},\"b\":{\"duration\":3}}}").getBytes(StandardCharsets.UTF_8));
            segment(zip, "a", 0, null);
            segment(zip, "b", 1, action(1, change(1, HOUSE, RUINS)));
        }
        var recorded = new RecordedBursts(temp);
        assertNull(recorded.far(0), "not before it is read");
        recorded.read(archive, id);
        FarPast past = recorded.far(1);
        assertNotNull(past);
        assertEquals(HOUSE, shown(past, 1, 4));
        assertEquals(RUINS, shown(past, 1, 5));
    }

    /** What a replay wrote over a section comes back whole, longer or shorter than before; nothing of it is left on the disk. */
    @Test
    void theReplaysFileKeepsTheLastOfEach(@TempDir Path temp) throws IOException {
        Path at = temp.resolve("replay/copy.tmp");
        FarFile file = new FarFile(at);
        Random random = new Random(3);
        byte[][] kept = new byte[20][];
        FarFile.Piece[] pieces = new FarFile.Piece[kept.length];
        for (int i = 0; i < 400; i++) {
            int of = random.nextInt(kept.length);
            random.nextBytes(kept[of] = new byte[random.nextInt(2000)]);
            pieces[of] = file.put(kept[of], pieces[of]);
        }
        for (int i = 0; i < kept.length; i++) assertArrayEquals(kept[i], file.read(pieces[i]));
        file.close();
        assertFalse(Files.exists(at));
    }

    /** An older recording has no such story: nothing is given to Voxy. */
    @Test
    void anOlderRecordingSaysNothing(@TempDir Path temp) throws IOException, InterruptedException {
        UUID id = UUID.randomUUID();
        Path archive = temp.resolve("replay.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry("metadata.json"));
            zip.write(("{\"uuid\":\"" + id + "\",\"chunks\":{\"a\":{\"duration\":3}}}").getBytes(StandardCharsets.UTF_8));
            segment(zip, "a", 0, null);
        }
        var recorded = new RecordedBursts(temp);
        recorded.read(archive, id);
        assertNull(recorded.far(1));
    }

    /** Three ticks; {@code far}, where there is one, after {@code before} of them. */
    private static void segment(ZipOutputStream zip, String name, int before, byte[] far) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        var out = new DataOutputStream(zip);
        out.writeInt(0xd780e884);
        out.writeByte(2);
        for (String kind : new String[]{"flashback:action/next_tick", FarPast.ACTION}) {
            out.writeByte(kind.length());
            out.write(kind.getBytes(StandardCharsets.UTF_8));
        }
        out.writeInt(0);
        for (int tick = 0; tick < 3; tick++) {
            if (tick == before && far != null) {
                out.writeByte(1);
                out.writeInt(far.length);
                out.write(far);
            }
            out.writeByte(0);
            out.writeInt(0);
        }
    }
}
