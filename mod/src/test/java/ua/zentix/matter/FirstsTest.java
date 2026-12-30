package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** All programs' first runs in one frame held it for seconds: the rehearsal meets a few a frame, and in the end all of them. */
class FirstsTest {
    @Test
    void aFrameMeetsFew() {
        Firsts f = new Firsts(); List<String> all = new ArrayList<>(); for (int i = 0; i < 30; i++) all.add("p" + i);
        int frames = 0;
        while (!all.stream().allMatch(f::met)) {
            f.begin(16); int fresh = 0;
            for (String p : all) { boolean known = f.met(p); if (f.may(p) && !known) fresh++; assertTrue(!f.met(p) || f.may(p), "one met runs again in the same frame"); }
            f.end(1); assertTrue(fresh <= Firsts.FEW); frames++; assertTrue(frames <= 30);
        }
        assertEquals(15, frames);
    }

    @Test
    void aFrameWithTimeLeftMeetsMore() {
        Firsts f = new Firsts(); f.begin(16); int fresh = 0;
        for (int i = 0; i < 9; i++) { if (i > 0 && !f.more()) break; for (int p = 0; p < 30; p++) if (!f.met("p" + p) && f.may("p" + p)) fresh++; }
        assertEquals(4 * Firsts.FEW, fresh);
    }

    @Test
    void outsideTheRehearsalNothingWaits() {
        Firsts f = new Firsts(); f.begin(16); f.end(1);
        for (int i = 0; i < 30; i++) assertTrue(f.may("p" + i));
    }

    @Test
    void theLongestGameFrameIsThatOfItsPrograms() {
        Firsts f = new Firsts(); f.begin(500); f.may("march"); f.end(2); f.begin(90); f.end(1);
        assertTrue(f.words().contains("90.0 ms of the game's (march)"), f.words());
    }

    /** A card without room for the grains never runs their programs: an event of a world's first seconds waited 200 frames for them. */
    @Test
    void whatDoesNotRunHereIsNotWaitedFor() {
        Firsts f = new Firsts(); f.begin(16); f.without("grains");
        assertTrue(f.met("grains")); assertTrue(f.may("a") && f.may("b"), "it takes no other's place in the frame");
    }
}
