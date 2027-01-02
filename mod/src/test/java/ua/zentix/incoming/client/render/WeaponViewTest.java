package ua.zentix.incoming.client.render;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.assertTrue;

class WeaponViewTest {
    /** Every weapon is told by its outline in the map's dark slots: the black Shahed-238 was four specks there. */
    @Test
    void noWeaponIsLostOnTheDarkPanel() {
        for (WeaponType w : WeaponType.values()) {
            int color = ClientWeaponSpec.of(w).airframe(false).far().color();
            double shown = (color >> 8 & 255) * WeaponView.lamp(color, true);
            assertTrue(shown >= 80, w + " is shown at " + shown + " of 255");
        }
    }
}
