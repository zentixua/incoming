package ua.zentix.matter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * What of the smoke a weak card pays for ({@code tools/matter_lab/weak.sh}): a battle of many blasts, stopped at some seconds and drawn from several places at several sizes of the screen, with all rays and short steps, and with the
 * fewest rays and the long steps a slow card gets ({@link Relief}; the columns of the steps and of the picture do not depend on one another); {@code cells=1,4}: with cells so many times the setting's, which changes nothing while bricks are short. A row each: the card's time of a whole step, of the light of a solution and of a frame's picture by pass. {@code many=600 over=90 radius=120 kg=20 at=10,45,90 widths=1280,1920,2560 views=mid,inside,far cells=1 slots=384 frames=16 rays=1,.25 steps=.05,.1}.
 */
final class LabWeak {
    private LabWeak() {}

    /** The passes of a picture, each frame's; all else but the light's comes once a step. */
    private static final List<String> PICTURE = List.of("place", "tiles", "march", "front", "wide", "resolve", "composite"), LIGHT = List.of("look", "light", "rim", "raise", "shade");

    static void run(File out, Map<String, String> set) throws Exception {
        LabScenes.words(set, "many over radius kg fuel weapon ground at widths views cells slots frames wind rays steps");
        set.putIfAbsent("many", "600"); set.putIfAbsent("over", "90"); set.putIfAbsent("radius", "120"); if (!set.containsKey("weapon")) set.putIfAbsent("kg", "20");
        String[] seconds = set.getOrDefault("at", "10,45,90").split(","), widths = set.getOrDefault("widths", "1280,1920,2560").split(","), views = set.getOrDefault("views", "mid,inside,far").split(","); set.remove("at");      // here they are moments, there a place
        String[] shares = set.getOrDefault("rays", "1,.25").split(","), lengths = set.getOrDefault("steps", ".05,.1").split(",");
        int frames = (int) LabScenes.f(set, "frames", 16); MatterSettings m = MatterSettings.MEDIUM; LabWorld w = LabScenes.world("open");
        System.out.println("WEAK cells sec view   rays width bricks covered | long parts step light | place tiles march front  wide resolve composite = picture | a frame at 20 a second, at 60");
        for (String cells : set.getOrDefault("cells", "1").split(",")) {
            MatterLab lab = new MatterLab(w, (int) LabScenes.f(set, "slots", 384), out); MatterEngine e = lab.engine; float coarser = Float.parseFloat(cells); e.law.angle = m.angle() * coarser; e.cells = coarser; e.law.few = MatterMemory.few(m.few(), e.grid.slots, m.bricks()); e.law.windX = LabScenes.f(set, "wind", 3); e.law.windZ = 1;
            LabStrikes strikes = new LabStrikes(set, w, false); strikes.begin(e); float[] c = LabScenes.camera("open", "mid", 0); e.eye(c[0], c[1], c[2]); MatterGl.watch = null; e.wait = true; double zero = e.time();
            for (String until : seconds) {
                while (e.time() - zero < Double.parseDouble(until) - 1e-3) { e.step(.05f, strikes.now(e, e.time() - zero, .05f)); lab.shine(List.of()); }
                if (until.equals(seconds[0])) { rows = false; row(lab, strikes, zero, cells, until, views[0], Integer.parseInt(widths[0]), frames, 1, .05f); rows = true; }      // a driver finishes a program at its first run
                for (String view : views) for (String width : widths) for (int i = 0; i < Math.max(shares.length, lengths.length); i++) row(lab, strikes, zero, cells, until, view, Integer.parseInt(width), frames, Double.parseDouble(shares[i % shares.length]), Float.parseFloat(lengths[i % lengths.length]));
            }
            lab.size(1); e.close();
        }
    }

    private static boolean rows; private static final int[] count = new int[12];

    private static void row(MatterLab lab, LabStrikes strikes, double zero, String cells, String second, String view, int width, int frames, double share, float dt) {
        MatterEngine e = lab.engine; float[] c = LabScenes.camera("open", view, 0); e.eye(c[0], c[1], c[2]); lab.size(width); lab.screen().rays(share); MatterGl.Watch watch = MatterGl.watch = new MatterGl.Watch();
        Map<String, Double> steps = new TreeMap<>(), pictures = new TreeMap<>(); int few = 4; int parts = 0; boolean counts = MatterPicture.defines.length > 0;
        for (int k = 0; k < few; k++) {      // a step, then the frames that show it, as at so many a second
            int was = e.steps; e.step(dt, strikes.now(e, e.time() - zero, dt)); parts += e.steps - was; lab.shine(List.of()); watch.sum().forEach((p, v) -> steps.merge(p, v / few, Double::sum));
            if (counts) e.picture.counted();
            for (int i = 0; i < frames / few; i++) { e.picture.at(e.picture.to() - dt + dt * few * i / frames); lab.frame(c, k + i == 0 ? null : c, k * frames / few + i, dt * few / frames, false); }
            if (counts) { int[] n = e.picture.counted(); for (int i = 0; i < n.length; i++) count[i] += n[i]; }
            watch.sum().forEach((p, v) -> { if (PICTURE.contains(p)) pictures.merge(p, v / (frames / few * few), Double::sum); });
        }
        MatterGl.watch = null; int[] n = count.clone(); java.util.Arrays.fill(count, 0); double step = 0, light = 0, picture = 0; for (var p : steps.entrySet()) if (LIGHT.contains(p.getKey())) light += p.getValue(); else step += p.getValue();
        if (!rows) return;      // count=1: tiles that met nothing have no ray in it
        if (counts) System.out.printf(Locale.ROOT, "COUNT x%s %4s %-6s %5d: a frame %d rays, %d in matter; a ray %.0f reads, %.0f in matter, %.0f samples%n", cells, second, view, width, n[2] / (frames / few * few), n[4] / (frames / few * few), (n[3] & 0xffffffffL) / (double) n[2], (n[5] & 0xffffffffL) / (double) Math.max(n[4], 1), n[6] / (double) n[2]);
        StringBuilder by = new StringBuilder(); for (String p : PICTURE) { double v = pictures.getOrDefault(p, 0.); picture += v; by.append(String.format(Locale.ROOT, " %5.2f", v)); }
        System.out.printf(Locale.ROOT, "WEAK x%s %4s %-6s %4.2f %5d %4d %5.0f %% | %4.2f %4.1f %5.2f %5.2f |%s = %6.2f | %6.2f %6.2f%n", cells, second, view, share, width, e.bricksInUse(), 100 * LabScenes.covered(lab), dt, parts / (double) few, step, light, by, picture, (step + light) * .05 / dt + picture, (step + light) / 60 / dt + picture);
    }
}
