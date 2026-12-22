package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Amounts;
import ua.zentix.incoming.client.matter.source.Dust;
import ua.zentix.incoming.client.matter.source.Front;
import ua.zentix.incoming.client.matter.source.MatterSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** The examples' sources by numbers; how their matter behaves the lab checks ({@code run.sh examples}). */
class LabExamplesTest {
    /** What a second of it gives is the same whatever it is asked in. */
    private static void even(MatterSource s, double seconds) {
        Amounts whole = s.total(), sum = Amounts.NONE; for (int i = 0; i < 100; i++) sum = sum.plus(s.released(i * seconds / 100, (i + 1) * seconds / 100));
        assertEquals(whole.matter(), sum.matter(), 1e-9 * whole.matter()); assertEquals(whole.heat(), sum.heat(), 1e-9 * Math.abs(whole.heat()));
        assertEquals(seconds, s.end());
    }

    @Test
    void fireAndChimneyGiveTheirPower() {
        MatterSource fire = LabExamples.campfire(60, 1), chimney = LabExamples.chimney(34, 60, 1); even(fire, 60); even(chimney, 60);
        assertEquals(Amounts.heat(50_000 * 2 / 3. * 60).heat(), fire.total().heat(), 1e-9 * fire.total().heat());
        assertTrue(chimney.total().heat() > 50 * fire.total().heat(), "a factory is no campfire");
        assertTrue(fire.total().mist() > 10 * fire.total().soot(), "damp wood smokes white");
    }

    @Test
    void fogIsColdAndOneSeesFiftyMetresInIt() {
        Amounts a = LabExamples.fog(30, 4, 1).total(); even(LabExamples.fog(30, 4, 1), 4);
        assertTrue(a.heat() < 0); assertEquals(3.912 / 50, a.matter() / (Math.PI * 900 * 3), 1e-9);
    }

    @Test
    void theStormLiftsSandAndLittleElse() {
        Front w = LabExamples.storm(180, 420, 15).wave(); assertNotNull(w);
        assertEquals(1.2, w.lifted(Dust.SAND, 300, 0, 60).fine(), 1e-9); assertEquals(.12, w.lifted(Dust.EARTH, 300, 0, 60).fine(), 1e-9);
        assertEquals(Amounts.NONE, w.lifted(Dust.SAND, 300, 0, 7.9), "it has not come yet");
        assertEquals(0, w.lifted(Dust.WATER, 300, 0, 60).matter(), "nothing off the sea"); assertEquals(36, w.end(), 1e-9);
    }

    /** They use what every user of the engine has: a law of ours in them would hide whose fault a wrong cloud is. */
    @Test
    void examplesKnowOnlyTheEngine() throws IOException {
        var m = Pattern.compile("^import (?:static )?(ua\\.zentix\\.\\S+);", Pattern.MULTILINE).matcher(Files.readString(Path.of("src/devtest/java/ua/zentix/incoming/client/matter/LabExamples.java")));
        while (m.find()) assertTrue(m.group(1).matches("ua\\.zentix\\.incoming\\.client\\.matter\\.source\\.(Amounts|Dust|Emitter|Front|MatterSource|Shape)"), m.group(1));
    }
}
