package ua.zentix.destruction.law;

import java.util.*;

/** The stone house of the shaking table (8a, 8b of #1699) from 0.3 g up: what it loses; and the house of boards with gas in a room (7b) by its pressure. */
final class Shaken {
    public static void main(String[] a) {
        StringBuilder l = new StringBuilder("stone house, g: blocks lost of 166:");
        for (double g = .3; g < .7; g += .04) l.append(String.format(Locale.ROOT, "  %.2f: %d", g, Exam.lost(Real.stone(6, 5), Real.blocks(Real.stone(6, 5)), new Real.Shake(g, 0)).size()));
        System.out.println(l);
        for (Real.Case c : Real.cases()) if (c.id().equals("7b")) {
            Real.Air was = (Real.Air) c.event();
            StringBuilder m = new StringBuilder("house of boards, kPa in the room: blocks lost of 512:");
            for (double k = 11; k < 22; k += 1) m.append(String.format(Locale.ROOT, "  %.0f: %d", k, Exam.lost(c.town(), Real.blocks(c.town()), new Real.Air(was.boxes(), new double[]{k * 1000}, was.seconds())).size()));
            System.out.println(m);
        }
    }
}
