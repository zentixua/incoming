package ua.zentix.incoming.client.nuclear;

import java.util.Locale;
import ua.zentix.base.api.Trace;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.nuclear.moment.Moment;
import ua.zentix.incoming.client.nuclear.moment.SceneClock;
import ua.zentix.incoming.client.nuclear.moment.Weights;

/**
 * One line in the log for a flash when its scene is over: what the player had of it and when, s after the flash. What a player tells of a strike ("no blow", "the eyes opened late") is checked
 * against it. A salvo is one line: the flashes that follow another are counted in it.
 */
final class FlashLog {
    /** What was the head of its salvo; this one if it is alone. */
    private FlashLog head = this;
    private int more, id = -1;
    private boolean begun, written;
    private double first, most, distance, seen = Double.NaN, blow = Double.NaN, volume, armUp = Double.NaN, armDown = Double.NaN, shut = Double.NaN, open = Double.NaN, ring = Double.NaN, roar = Double.NaN;
    private String noBlow = "no light", noArm = "";

    /** The first frame that has it; {@code before}: the last flash before it, null: none is remembered. */
    void begin(Moment m, FlashLog before, double gap) {
        if (begun) return;
        begun = true;
        first = m.strength();
        distance = m.distance();
        id = m.id();
        tell(m.seen() ? "flash.seen" : "flash.hidden", m.age(), first, "light %.0f m off", distance);
        if (before == null || gap > SceneClock.APART || before.head.written) return;
        head = before.head;
        head.more++;
    }

    /** Its detonation: asked for before the first frame has it. */
    FlashLog of(int id) {
        this.id = id;
        return this;
    }

    void blow(double age, double loud) {
        if (!Double.isNaN(blow)) return;
        blow = age;
        volume = loud;
        tell("flash.blow", age, loud, "volume of the blow");
    }

    void noBlow(String why) {
        if (!Double.isNaN(blow)) return;
        if (!why.equals(noBlow)) tell("flash.blow.refused", Double.NaN, 0, why);
        noBlow = why;
    }

    void roar(double age) {
        if (Double.isNaN(roar)) tell("flash.roar", age, 0, "the world is heard again");
        roar = age;
    }

    /** This frame; the weights are the scene's. {@code lids}: how far they are shut in the picture. */
    void frame(Moment m, Weights w, double lids, double arm, String none, double rings) {
        double age = m.age();
        most = Math.max(most, m.strength());
        if (Double.isNaN(seen) && m.seen()) {
            seen = age;
            tell("flash.ball", age, m.strength(), "light: the ball is in sight");
        }
        if (Double.isNaN(shut) && lids > .9 * w.eyesShut() && w.eyesShut() > .5) {
            shut = age;
            tell("eyes.shut", age, lids, "how far the lids are down");
        }
        if (!Double.isNaN(shut) && Double.isNaN(open) && w.eyesShut() < .2) {
            open = age;
            tell("eyes.open", age, lids, "how far the lids are down");
        }
        if (Double.isNaN(armUp) && arm > .6) {
            armUp = age;
            tell("hand.up", age, arm, "how far the arm is up");
        }
        if (!Double.isNaN(armUp) && Double.isNaN(armDown) && arm < .05) {
            armDown = age;
            tell("hand.down", age, arm, "how far the arm is up");
        }
        if (!none.isEmpty() && !none.equals(noArm)) {
            noArm = none;
            tell("hand.refused", age, 0, none);
        }
        if (Double.isNaN(ring) && rings > .003) {
            ring = age;
            tell("flash.ring", age, rings, "volume of the ring");
        }
    }

    /** The same moment for a Java recording. {@code first}: what the second number is, or why. */
    private void tell(String what, double age, double number, String first, Object... of) {
        if (Trace.on()) Trace.write(what, null, age, number, "s after flash #" + id + ", " + first, of);
    }

    /** Its scene is over. {@code wave}: when the front met the camera, NaN: it did not. */
    void end(int id, double wave) {
        if (!begun || written) return;
        written = true;
        if (head != this) return;
        Incoming.LOG.info("Flash {}{}: {} blocks, light {} at first, {} at most, ball seen {}; blow {}; lids shut {}, open {}; arm {}; ring {}; roar {}; wave {}", id, more > 0 ? " and " + more + " more" : "",
                Math.round(distance), number(first), number(most), at(seen), Double.isNaN(blow) ? "none (" + noBlow + ")" : at(blow) + " volume " + number(volume), at(shut), at(open),
                Double.isNaN(armUp) ? "none" + (noArm.isEmpty() ? "" : " (" + noArm + ")") : "up " + at(armUp) + ", down " + at(armDown), at(ring), at(roar), at(wave));
    }

    private static String number(double v) { return String.format(Locale.ROOT, "%.2f", v); }

    private static String at(double t) { return Double.isNaN(t) ? "never" : number(t) + " s"; }
}
