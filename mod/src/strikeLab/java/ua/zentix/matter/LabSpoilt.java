package ua.zentix.matter;

import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import java.io.File;
import java.util.Locale;

/** The card loses what the engine keeps there, as a player's did at a change of the window's size: a fire that burns on and a cloud whose source is over, the account written over by floats and by zeros, then the volumes of the matter as well. */
final class LabSpoilt {
    private LabSpoilt() {}

    static void run(File out) throws Exception {
        LabPlay play = null; boolean good = true;
        for (String what : new String[]{"floats", "zeros", "smoke"}) {
            if (play != null) play.matter.reset(); MatterLab lab = new MatterLab(LabScenes.world("strike"), 96, out); play = play == null ? new LabPlay(lab, new Vec3(0, 6, -90)) : new LabPlay(lab, play.eye, play.matter, play.air); play.air.now = 0; play.air.windX = 3; Matter m = play.matter;
            m.add(LabExamples.oil(1e5, 7), new Vec3(-20, 0, 0), 0, 0, 7).steady(); m.add(MatterSource.of(Emitter.steady(Amounts.matter(3000, 3000, 0, 0), 0, .4, Shape.ball(0, 8, 0, 5), Dust.EARTH, .4, 3)), new Vec3(20, 0, 20), 0, 0, 3);
            play.begin(0, 0, 0); while (play.time() < 2) play.step(); MatterEngine e = lab.engine; double air = e.totals[0] + e.totals[1];
            GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, e.lifted); float[] by = new float[GL15C.glGetBufferParameteri(GL43C.GL_SHADER_STORAGE_BUFFER, GL15C.GL_BUFFER_SIZE) / 4]; if (!what.equals("zeros")) for (int i = 0; i < by.length; i++) by[i] = i % 3 - 1 + .25f * i; GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, by);
            boolean gone = what.equals("smoke"); if (gone) for (int t : new int[]{e.m, e.m1, e.n, e.n1}) GL44C.glClearTexImage(t, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, new float[4]);
            double at = play.air.now; int faults = e.runaway.times;
            if (gone) {
                // the next frames see it and let the engine go; the lab makes the new one, as the game does in the frame after
                for (int i = 1; i < 20 && m.engine == e; i++) play.to(at + i * .05); boolean left = m.engine == null;
                if (left) { double now = play.air.now; lab = new MatterLab(LabScenes.world("strike"), 96, out); play = new LabPlay(lab, play.eye, m, play.air); play.join(now); for (int i = 1; i < 20; i++) play.to(now + i * .05); e = lab.engine; faults = 0; } good &= left;
            } else for (int i = 1; i < 20; i++) play.to(at + i * .05);
            double held = e.totals[0] + e.totals[1], lost = Math.max(Math.abs(e.missing(0)), Math.abs(e.missing(1))), least = gone ? 1 : .95 * air; boolean ok = m.engine == e && held > least && lost < .01 && e.runaway.times == faults && e.broken == 0; good &= ok;
            System.out.printf(Locale.ROOT, "%s %s: %.0f m2 in the air before, %.0f a second later, %.2f %% of it not in the account, runaway told %d times%n", ok ? "mended" : "FAILED spoilt", what, air, held, 100 * lost, e.runaway.times - faults);
        }
        // a driver that always does so: it ends. The loss above is the first of them where this machine came here within the half minute that Matter counts them in, and else none
        int n = 0; Matter m = play.matter; for (; n < 9 && !MatterEngine.unmarked; n++) { m.engine.lost = true; play.to(play.air.now + .05); double now = play.air.now; play = new LabPlay(new MatterLab(LabScenes.world("strike"), 96, out), play.eye, m, play.air); play.join(now); }
        boolean ends = MatterEngine.unmarked && (n == Matter.OFTEN || n == Matter.OFTEN + 1); System.out.printf("%s: smoke that was lost again and again began anew %d times more, then no more%n", ends ? "mended" : "FAILED spoilt", n); good &= ends;
        if (!good) System.exit(1);
    }
}
