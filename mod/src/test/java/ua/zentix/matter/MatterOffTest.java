package ua.zentix.matter;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Off is no work on the card at all. There is no card here, and no engine behind the pass: whatever asked either of them for anything would throw. */
class MatterOffTest {
    @Test
    void aPassThatIsOffAsksNothingOfTheCard() throws Exception {
        MatterDraw pass = new MatterDraw(null); var failed = MatterDraw.class.getDeclaredField("failed"); failed.setAccessible(true); failed.setBoolean(pass, true);
        for (int frame = 0; frame < 100; frame++) for (boolean own : new boolean[]{true, false}) {
            MatterView view = own ? pass.own : new MatterView(); view.drawn = true;
            pass.prepare(); pass.unseen(null, null); pass.rests(); pass.draw(view, new Matter.Frame(null, null, 0, new Matrix4f(), 2561, 1601, own, 1, 7, 0, 0, new float[32], null, new float[3], new float[3]));
            assertFalse(view.drawn, "what others ask for the smoke in front of them finds none");
        }
        assertTrue(pass.failed()); assertFalse(pass.ready()); assertFalse(pass.holds()); assertTrue(MatterGl.held() == 0 && !MatterGl.stocked());
    }
}
