package ua.zentix.sandbox;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The sandbox's own words: from chat ({@code /fx …}) and from a file it is one line, and a wrong one fails before anything played. */
class WordsTest {
    private static Command ok(String line) {
        Command c = Command.parse(line);
        Words.check(c);
        return c;
    }

    @Test
    void readsALineFromChatAndFile() {
        assertEquals(new Command("cam", List.of("60", "10")), Command.parse("/fx cam 60  10\n"));
        assertEquals("cam 60 10", Command.parse(" CAM 60 10").toString());
        assertThrows(IllegalArgumentException.class, () -> Command.parse(" "));
    }

    /** Every word is checked, so none can be forgotten in one of the two lists. */
    @Test
    void knowsEachOfItsWords() {
        for (String w : Words.ALL) {
            try {
                Words.check(new Command(w, List.of()));
            } catch (IllegalArgumentException e) {
                if (e.getMessage().startsWith("no command")) throw e;
            }
        }
    }

    /** Films: every frame's second, the last one included. */
    @Test
    void readsFilms() {
        assertArrayEquals(new double[] {10, 10.5, 11, 11.5, 12}, Words.filmed(ok("film a 2 10 12")), 1e-9);
        assertEquals(1801, Words.filmed(ok("film a 30 0 60")).length);
        assertEquals(-.5, Words.filmed(ok("film a 30 -0.5 20"))[0]);
    }

    @Test
    void shotsKeepTimesInOrder() {
        Command c = ok("shots drone_50 0,0.1,0.5,3 4");
        assertArrayEquals(new double[] {0, 0.1, 0.5, 3}, Words.times(c));
        assertEquals(4, c.number(2, 0));
        // before the start of the effect: not earlier than −10 s
        assertArrayEquals(new double[] {-0.5, 0.1, 1}, Words.times(ok("shots wall -0.5,0.1,1 3")));
    }

    @Test
    void takesWhatIsWellWritten() {
        for (String line : List.of("do summon tnt ~ ~ ~", "server tick freeze", "size 1200x500", "pause on", "snap a_day", "snap tv 20 5 90 4", "zoom 16", "stance fly", "weather rain", "air light",
                "air 468000", "air standard real", "walk 5.6 1 12", "walk 4.3 aside", "walk 4.3 1 5 aside", "bob walk", "bob 0.5", "bob off", "film a 144 0 1", "film a 30 0 12 asis", "time day", "time night", "time 0", "time 13000", "later 20 10 1 -4 10 3 -2 air", "later now 6 -6 -2 11 -1 2 air",
                "later off", "later 0.5 server say x", "later 5 10 1 -1 10 1 -1 oak_door[facing=west,half=lower]", "scenery house broken", "scenery sand")) ok(line);
    }

    @Test
    void wrongOnesFailBeforeRunning() {
        // "." and ".." are directory names too: the take would replace fx/out or fx itself
        for (String bad : List.of("do", "server", "size 12", "size 0x500", "pause", "pause maybe", "snap ../x", "snap tv near", "film a 30 5 5", "film a 30 0 5 big", "film ../a 30 0 5", "walk 5 3 1", "walk aside", "bob", "bob fast", "film a 500 0 1", "shots a 1,0.5", "shots ../x 1",
                "shots . none 2", "shots .. none 2", "shots wall -11,0 3", "cam far", "fire 99", "hud maybe", "again now", "time noon", "time -100", "time 3e9", "time 13000.5", "zoom 0.5", "zoom",
                "zoom 1000", "track maybe", "stance", "stance fly now", "stance maybe", "weather", "weather snow", "weather rain now", "air", "air calm", "air -5", "air light now",
                "scenery sand open", "later", "later 5", "later 5 server", "later -1 server say x", "later -1 0 0 0 1 1 1 air", "later 5 3 0 0 1 1 1 air", "later 5 0 0 0 0.5 1 1 air",
                "later 5 -30 0 -30 30 5 30 air", "later 5 0 0 90 1 1 91 air", "later 5 0 0 0 1 1 1 air;stop", "later off 1"))
            assertThrows(IllegalArgumentException.class, () -> ok(bad), bad);
    }
}
