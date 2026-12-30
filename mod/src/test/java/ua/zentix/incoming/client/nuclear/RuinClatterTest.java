package ua.zentix.incoming.client.nuclear;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.base.api.sound.Spectrum;
import ua.zentix.incoming.client.sound.Clatter;
import ua.zentix.incoming.client.sound.Sources;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Sounds of a town's ruins ({@link RuinClatter}): the work is spread over ticks and threads, what is heard and when is not touched by it. */
class RuinClatterTest {
    private static final Detonation D = new Detonation(7, new Vec3(0, 64, 0), 64, 15, true, 1000, 0, 0, 20_000, 0, 1, false, 1);
    private static final Vec3 EAR = new Vec3(500, 66, 20);

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        Bootstrap.bootStrap();
    }

    private record Chunk(WaveEvents.Receipt batch, double[] kg) {
        long at() { return batch.receivedAt(); }
        List<S2C.NukeDebris.Piece> pieces() { return batch.packet().pieces(); }
    }

    /** A town of chunks between the burst and the ear and past it, each given up as the front reaches it. */
    private static List<Chunk> town() {
        Random random = new Random(5);
        List<Chunk> out = new ArrayList<>();
        for (int cx = 2; cx < 40; cx += 2) {
            for (int cz = -4; cz <= 4; cz += 2) {
                List<S2C.NukeDebris.Piece> pieces = new ArrayList<>();
                double[] kg = new double[48];
                for (int i = 0; i < kg.length; i++) {
                    boolean glass = i % 6 == 0;
                    pieces.add(new S2C.NukeDebris.Piece(new BlockPos(16 * cx + random.nextInt(16), 65 + random.nextInt(12), 16 * cz + random.nextInt(16)),
                            (glass ? Blocks.GLASS : Blocks.STONE_BRICKS).defaultBlockState()));
                    kg[i] = i % 17 == 3 ? 0 : glass ? -25 : 2300;
                }
                long at = (long) Math.ceil(D.arrivalTicks(Math.hypot(16 * cx + 8, 16 * cz + 8)));
                out.add(new Chunk(new WaveEvents.Receipt(at, out.size(), new S2C.NukeDebris(7, pieces, 200), at), kg));
            }
        }
        return out;
    }

    private static Clatter clatter() {
        return new Clatter(new Spectrum[]{Sources.RUIN_GLASS.spectrum(), Sources.RUIN_CLATTER.spectrum()});
    }

    /** What is heard in each tick, when every landing is asked at once ({@code all}) or only those that are due, with workers or with none that ever comes to it. */
    private static List<List<Clatter.Play>> heard(boolean all, boolean workers) {
        RuinClatter ruins = new RuinClatter(D, workers ? Runnable::run : r -> { }, null);
        Clatter clatter = clatter();
        List<Chunk> town = town();
        List<List<Clatter.Play>> out = new ArrayList<>();
        for (int t = 0; t < 200; t++) {
            for (Chunk c : town) if (c.at() == t) ruins.add(c.batch, c.pieces(), c.kg);
            ruins.tick(t, t, EAR, p -> 65, clatter, () -> all);
            List<Clatter.Play> now = new ArrayList<>();
            clatter.tick(t, EAR.x, EAR.y, EAR.z, Propagation.Weather.NIGHT, now);
            out.add(now);
        }
        assertTrue(ruins.idle());
        return out;
    }

    @Test
    void whatIsPutOffIsHeardInTheSameTickAndAsLoud() {
        List<List<Clatter.Play>> plain = heard(true, true);
        int sounds = plain.stream().mapToInt(List::size).sum(), chunks = plain.stream().flatMap(List::stream).mapToInt(Clatter.Play::events).sum();
        assertTrue(sounds >= 6 && chunks >= 150, "a town is heard: " + sounds + " sounds of " + chunks);
        for (boolean workers : new boolean[]{true, false}) {
            List<List<Clatter.Play>> spread = heard(false, workers);
            for (int t = 0; t < plain.size(); t++) {
                assertEquals(plain.get(t).size(), spread.get(t).size(), "tick " + t);
                for (int i = 0; i < plain.get(t).size(); i++) {
                    Clatter.Play a = plain.get(t).get(i), b = spread.get(t).get(i);
                    assertEquals(a.kind(), b.kind());
                    assertEquals(a.events(), b.events());
                    assertEquals(a.level(), b.level(), 1e-9);
                    assertEquals(a.x(), b.x(), 1e-6);
                    assertEquals(a.z(), b.z(), 1e-6);
                }
            }
        }
    }

    /** Two hundred chunks of one tick, a second from the ear: with no time to spare the world is asked for none of them, and later for the nearest first. */
    @Test
    void aTickAsksTheWorldOnlyForWhatItHasTimeFor() {
        RuinClatter ruins = new RuinClatter(D, Runnable::run, null);
        int[] asked = {0};
        double[] kg = {2300};
        for (int i = 0; i < 200; i++) {
            var pieces = List.of(new S2C.NukeDebris.Piece(new BlockPos(40 + i % 100, 70, i / 100), Blocks.STONE.defaultBlockState()));
            ruins.add(new WaveEvents.Receipt(3, i, new S2C.NukeDebris(7, pieces, 1), 3), pieces, kg);
        }
        Clatter clatter = clatter();
        List<Integer> places = new ArrayList<>();
        RuinClatter.Landing world = p -> {
            asked[0]++;
            places.add(p.getX());
            return 65;
        };
        ruins.tick(4, 4, EAR, world, clatter, () -> true);
        assertEquals(0, asked[0], "the ruins are not in the client's world yet");
        ruins.tick(5, 5, EAR, world, clatter, () -> false);
        assertEquals(0, asked[0], "none can be heard yet");
        assertEquals(200, ruins.waiting());
        ruins.tick(6, 6, EAR, world, clatter, () -> asked[0] < 10);
        assertEquals(10, asked[0]);
        assertTrue(places.stream().allMatch(x -> x >= 135), "what is heard first: " + places);
        ruins.tick(7, 500, EAR, world, clatter, () -> false);
        assertEquals(200, asked[0], "all are due");
        assertTrue(ruins.idle());
    }
}
