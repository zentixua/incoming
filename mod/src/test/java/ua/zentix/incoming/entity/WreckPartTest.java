package ua.zentix.incoming.entity;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WreckPartTest {
    /** Kept wrecks save the part's ordinal: existing parts keep their place, new ones go at the end. */
    @Test
    void savedOrdinalsStayAppendOnly() {
        List<String> saved = List.of("DRONE_BODY", "DRONE_PROP", "DRONE_BOOSTER", "MISSILE_BODY", "MISSILE_WING_L", "MISSILE_WING_R",
                "MISSILE_INTAKE", "MISSILE_BOOSTER", "LOITER_BODY", "LOITER_WINGS", "LOITER_PROP", "BOMBER_BODY", "BOMBER_DOOR_L_IN",
                "BOMBER_DOOR_L_OUT", "BOMBER_DOOR_R_IN", "BOMBER_DOOR_R_OUT", "BOMB_BODY");
        List<String> now = Arrays.stream(WreckPart.values()).map(Enum::name).toList();
        assertEquals(saved, now.subList(0, Math.min(saved.size(), now.size())), "a saved part moved or was removed");
    }
}
