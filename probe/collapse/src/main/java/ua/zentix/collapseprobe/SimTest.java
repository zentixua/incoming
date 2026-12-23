package ua.zentix.collapseprobe;

import java.nio.file.*;

/** The model alone, without the game: counts and cost per scene. */
final class SimTest {
    static Path lib() { return Path.of(System.getProperty("probe.jolt")); }
    public static void main(String[] a) throws Exception {
        Sim.load(lib());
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
