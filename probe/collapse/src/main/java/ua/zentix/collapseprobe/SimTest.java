package ua.zentix.collapseprobe;

import java.nio.file.*;

/** The model alone, without the game: counts and cost per scene. */
final class SimTest {
    static Path lib() { return Path.of(System.getProperty("probe.jolt")); }
    /** the contract calls on the wooden house: untouched it stands, an open event holds, a slow burn brings it down */
    static void calls() {
        var sc = Scenes.get("wood"); int all = sc.vox().size();
        var s = new Sim(sc.nx(), sc.ny(), sc.nz(), sc.vox(), 7, 1); s.active = true; run(s, 3); check("untouched stands", s.count(0) == all, s);
        s.open(); for (int x = 20; x < 29; x++) for (int z = 20; z < 28; z++) s.remove(x, 0, z, 0, 0, 0, true);
        int held = s.count(0); run(s, .5f); check("open holds", s.count(0) == held, s); s.close(); run(s, 6); check("closed falls", s.count(0) < held / 2, s); s.free();
        s = new Sim(sc.nx(), sc.ny(), sc.nz(), sc.vox(), 7, 1); float t = 0;
        for (float left = .9f; left >= 0; left -= .1f) {
            for (int x = 20; x < 29; x++) for (int y = 0; y < 4; y++) for (int z = 20; z < 24; z++) s.weakened(x, y, z, left < .05f ? 0 : left);
            run(s, 1); if (left > .65f) check("scorched stands", s.count(0) > all - 20, s); System.out.printf("  burn: left %.1f standing %d%n", left, s.count(0));
        }
        run(s, 6); check("burnt half falls", s.count(0) < all * .7, s); s.free();
        s = new Sim(sc.nx(), sc.ny(), sc.nz(), sc.vox(), 7, 1); s.open(); s.remove(20, 0, 20, 0, 0, 0, true); run(s, 1.5f); check("left open closes itself, one post lost, house stands", s.open == 0 && s.count(0) > all - 20, s); s.free();
        var f = new java.util.HashMap<>(sc.vox()); for (int x = 40; x < 45; x++) f.put(x + sc.nx() * (40 + sc.nz() * 9), Mat.STONE);
        s = new Sim(sc.nx(), sc.ny(), sc.nz(), f, 7, 1); s.open(); s.remove(43, 9, 40, 0, 0, 0, true); s.close(); run(s, 5); check("floating build hangs, its cut end falls", s.count(0) == f.size() - 2, s); s.free();
    }
    static void run(Sim s, float t) { for (int i = 0; i < t * 60; i++) s.step(); }
    static void check(String what, boolean ok, Sim s) { System.out.printf("%s %s: standing %d rubble %d gone %d%n", ok ? "OK  " : "FAIL", what, s.count(0), s.count(3), s.count(2)); }
    public static void main(String[] a) throws Exception {
        Sim.load(lib());
        calls();
        for (String name : a) {
            var sc = Scenes.get(name); long t = System.nanoTime();
            var s = new Sim(sc.nx(), sc.ny(), sc.nz(), sc.vox(), 7, 1); int h = 0; long worst = 0;
            System.out.printf("%s blocks %d init %d ms%n", name, s.n, (System.nanoTime() - t) / 1000000);
            for (int i = 1; i <= sc.dur() * 60; i++) {
                while (h < sc.hits().length && s.time >= sc.hits()[h].t()) System.out.println("  hit broke " + s.blast(sc.hits()[h++]));
                long q = System.nanoTime(); s.step(); worst = Math.max(worst, System.nanoTime() - q);
                if (i % 15 == 0 && !s.bodies.isEmpty()) { var b = s.bodies.stream().max(java.util.Comparator.comparingInt(x -> x.v.length)).get(); var up = b.rot.transform(new org.joml.Vector3f(0, 1, 0)); System.out.printf("    %.2f biggest %d tilt %.0f v %.1f%n", s.time, b.v.length, Math.toDegrees(Math.acos(Math.min(1, up.y))), b.vel.length()); }
                if (i % 60 == 0) System.out.printf("  t %2d standing %d bodies %d rubble %d gone %d%n", i / 60, s.count(0), s.bodies.size(), s.count(3), s.count(2));
            }
            System.out.printf("  total ms: structure %d physics %d pieces %d; worst step %.1f ms%n", s.nsStructure / 1000000, s.nsPhysics / 1000000, s.nsBodies / 1000000, worst / 1e6);
        }
    }
}
