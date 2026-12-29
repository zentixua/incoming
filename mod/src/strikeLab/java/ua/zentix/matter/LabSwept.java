package ua.zentix.matter;

import net.minecraft.world.phys.Vec3;
import ua.zentix.blast.client.LandBlast;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.scene.Scene;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Dust that lies on a street once, lifted by the waves of charges through the whole of {@link Matter}: one after another in the open, one in a shut yard and then one in the street, two that a joiner is told of newest first.
 * {@code kg=} of a charge.
 */
final class LabSwept {
    private LabSwept() {}

    private record Blast(double at, double x) {}

    private static LabPlay was;

    /** Fine dust the waves of {@code all} lift, m², in the order they are told; {@code late}: the clock of one who joins, 0: seen from the first; {@code yard}: walls round x = 0. */
    private static double raised(File out, double kg, boolean yard, double late, Blast... all) throws Exception {
        int half = 96; LabWorld w = new LabWorld(-half, -half, 2 * half, 2 * half, -16, 32); w.ground = Dust.GREY; w.walls = Dust.GREY;
        if (yard) { w.box(-9, 0, -9, 9, 24, 9, 2); w.box(-6, 0, -6, 6, 24, 6, 0); }
        MatterLab lab = new MatterLab(w, 128, out); Vec3 eye = new Vec3(20, 12, -60); if (was != null) was.matter.reset(); LabPlay play = was = was == null ? new LabPlay(lab, eye) : new LabPlay(lab, eye, was.matter, was.air); play.air.now = 0;
        Front wave = LandBlast.wave(Map.of(Dust.GREY, Scene.Lies.SETTLED), kg, 0, .5); double end = late + .2;
        for (Blast b : all) { end = Math.max(end, b.at + 1); play.at(late > 0 ? late : b.at, () -> play.matter.add(new MatterSource(List.of(), wave), new Vec3(b.x + .5, .5, .5), 0, b.at, 5)); }
        if (late > 0) play.join(late); else play.begin(0, 0, 0);
        while (play.air.now < end || play.matter.past()) play.to(play.air.now + .05);
        System.out.printf(Locale.ROOT, "  %.0f m2, bricks %d%n", lab.engine.raised, lab.engine.bricksInUse()); return lab.engine.raised;
    }

    static void run(File out, Map<String, String> set) throws Exception {
        double kg = LabScenes.f(set, "kg", 8); Blast yard = new Blast(0, 0), street = new Blast(1.5, 24), first = new Blast(0, 24);
        double alone = raised(out, kg, true, 0, street), shut = raised(out, kg, true, 0, yard), after = raised(out, kg, true, 0, yard, street), twice = raised(out, kg, true, 0, first, street), joined = raised(out, kg, true, 4, street, first);
        System.out.printf(Locale.ROOT, "swept: a charge in the street lifts %.0f m2, one in the shut yard %.0f, the street's after it %.0f more; two in the street %.0f, told to a joiner newest first %.0f%n", alone, shut, after - shut, twice, joined);
        boolean good = alone > 0 && Math.abs(after - shut - alone) < .02 * alone && twice < 1.6 * alone && twice > alone && Math.abs(joined - twice) < .02 * twice;
        if (!good) { System.out.println("swept: FAILS"); System.exit(1); }
    }
}
