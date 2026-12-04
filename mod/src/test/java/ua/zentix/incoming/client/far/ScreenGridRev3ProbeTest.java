package ua.zentix.incoming.client.far;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.HeroTiles;
import ua.zentix.incoming.client.fx.layer.HeroTilesAccess;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.nuclear.MushroomField;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Third review round of the screen grid's carve ({@code hero.glsl heroCarve} + {@code heroGridTo}, mirrored by {@link CarveMirror}):
 * a stop must keep no halo of what the walk saw, a found volume across the stop's bin no seam, thin matter its side of a near
 * volume; the walk's reads are bounded.
 */
class ScreenGridRev3ProbeTest {
    static final int SLICES = CarveMirror.SLICES, PER_BIN = CarveMirror.PER_BIN;

    static double boundary(int k) {
        return CarveMirror.boundary(k);
    }

    /**
     * A stop keeps the residual from the start of the bin it stopped in; what the walk saw must not leave its blur there (a halo). A
     * cloud's margin (envelope on the ray, no billows: cells' blur 0.5, the rev-2 probe's halo) among thin plume edges (billowed
     * depth 0.05 each, found): (a) the margin before a fourth edge in its bin, (b) behind three edges (three found once stopped the
     * walk there, drawn 0.522 for 0.861 both); (c) a margin the walk saw in the bin where GRID_ENVELOPED stops it (fifteen thin
     * gaps in front, the stop at a 0.1-deep volume behind the margin): truth 0.905.
     */
    @Test
    void aStopKeepsNoHaloBehindThinFoundOnes() throws IOException {
        CarveMirror m = new CarveMirror();
        double s12 = boundary(12 * PER_BIN) / CarveMirror.AXIS;
        List<CarveMirror.Vol> gaps = new ArrayList<>();
        for (int i = 0; i < m.envelopedMost - 1; i++) gaps.add(new CarveMirror.Vol(30 + 15 * i, 40 + 15 * i, 0.04, 0, 0.04));
        List<CarveMirror.Vol> c = new ArrayList<>(gaps);
        c.add(new CarveMirror.Vol(s12 + 20, s12 + 80, 0.5, 0, 0.5));
        c.add(new CarveMirror.Vol(s12 + 30, s12 + 90, 0.1, 0.1, 0.1));
        List<List<CarveMirror.Vol>> rays = List.of(
                List.of(new CarveMirror.Vol(120, 140, 0.05, 0.05, 0.05), new CarveMirror.Vol(150, 170, 0.05, 0.05, 0.05),
                        new CarveMirror.Vol(s12 + 20, s12 + 80, 0.6, 0, 0.5), new CarveMirror.Vol(s12 + 25, s12 + 45, 0.05, 0.05, 0.05),
                        new CarveMirror.Vol(s12 + 30, s12 + 90, 0.0, 0, 0)),
                List.of(new CarveMirror.Vol(120, 140, 0.05, 0.05, 0.05), new CarveMirror.Vol(150, 170, 0.05, 0.05, 0.05),
                        new CarveMirror.Vol(180, 200, 0.05, 0.05, 0.05), new CarveMirror.Vol(s12 + 20, s12 + 80, 0.6, 0, 0.5),
                        new CarveMirror.Vol(s12 + 30, s12 + 90, 0.0, 0, 0)),
                c);
        StringBuilder bad = new StringBuilder();
        String[] names = {"(a) margin seen in the stop's bin", "(b) margin behind three thin edges", "(c) margin seen in the bin a cap stopped in"};
        for (int i = 0; i < rays.size(); i++) {
            double[] r = m.whole(rays.get(i), 2000);
            System.out.printf(Locale.ROOT, "%s: grid transmittance drawn %.3f, true %.3f (stopped %b)%n", names[i], r[0], r[1], m.stopped);
            if (Math.abs(r[0] - r[1]) > 0.05) bad.append(String.format(Locale.ROOT, " [%s: %.3f for %.3f]", names[i], r[0], r[1]));
        }
        assertTrue(m.stopped, "case (c) stops the walk");
        assertTrue(bad.isEmpty(), "halo kept past a stop:" + bad);
    }

    /**
     * A found volume whose span crosses the start of the bin the walk stopped in takes its blur out by the share of its span past
     * it (whole or nothing by its middle drew a seam: 0.192 / 0.301 across the boundary for 0.301). Ray: fifteen thin gaps in front
     * (GRID_ENVELOPED less one), a cloud (own depth 1.0, cells' blur 1.0) 25-75 % across the boundary, then a 0.1-deep volume in
     * that bin where the walk stops; and with two thin found in front and no stop.
     */
    @Test
    void aFoundVolumeAcrossTheStopBinHasNoSeam() throws IOException {
        CarveMirror m = new CarveMirror();
        double s = boundary(13 * PER_BIN) / CarveMirror.AXIS;
        StringBuilder bad = new StringBuilder();
        for (boolean stop : new boolean[]{true, false})
            for (double share : new double[]{0.25, 0.45, 0.55, 0.75}) {
                // the cloud's span 60 m, `share` of it past the bin boundary
                double a = s - 60 * (1 - share), b = s + 60 * share;
                List<CarveMirror.Vol> vols = new ArrayList<>();
                if (stop) for (int i = 0; i < m.envelopedMost - 1; i++) vols.add(new CarveMirror.Vol(30 + 15 * i, 40 + 15 * i, 0.04, 0, 0.04));
                else {
                    vols.add(new CarveMirror.Vol(100, 120, 0.1, 0.1, 0.1));
                    vols.add(new CarveMirror.Vol(130, 150, 0.1, 0.1, 0.1));
                }
                vols.add(new CarveMirror.Vol(a, b, 1.0, 1.0, 1.0));
                vols.add(new CarveMirror.Vol(s + 5, s + 40, 0.1, 0.1, 0.1));
                double[] r = m.whole(vols, 4000);
                System.out.printf(Locale.ROOT, "found cloud %.0f %% past the stop bin's start (stopped %b): drawn %.3f, true %.3f%n", 100 * share,
                        m.stopped, r[0], r[1]);
                if (m.stopped != stop) bad.append(String.format(Locale.ROOT, " [%.0f %%: stopped %b]", 100 * share, m.stopped));
                if (Math.abs(r[0] - r[1]) > 0.05) bad.append(String.format(Locale.ROOT, " [%.0f %%: %.3f for %.3f]", 100 * share, r[0], r[1]));
            }
        assertTrue(bad.isEmpty(), "found cloud across the stop bin's boundary:" + bad);
    }

    /**
     * Thin matter keeps its side of a near volume (ray-marched, opaque): drawn at one depth-weighted place, the haze in front of
     * it went behind it (1.000 for 0.882). Ray: twelve thin crossings of depth 0.025 (an old raid's spread haze), five in front of a
     * near cloud at 500 m and seven behind; the grid's transmittance in front of the near cloud and behind it, against the truth.
     */
    @Test
    void thinMatterKeepsItsSideOfANearVolume() throws IOException {
        CarveMirror m = new CarveMirror();
        List<CarveMirror.Vol> vols = new ArrayList<>();
        for (int i = 0; i < 5; i++) vols.add(new CarveMirror.Vol(200 + 40 * i, 230 + 40 * i, 0.025, 0.025, 0.025));
        for (int i = 0; i < 7; i++) vols.add(new CarveMirror.Vol(700 + 40 * i, 730 + 40 * i, 0.025, 0.025, 0.025));
        double entry = 500, scene = 2000;
        m.carve(vols, scene, entry);
        double front = m.gridTo(0, entry), frontTrue = Math.exp(-CarveMirror.truth(vols, 0, entry));
        double back = m.gridTo(entry, scene), backTrue = Math.exp(-CarveMirror.truth(vols, entry, scene));
        System.out.printf(Locale.ROOT, "haze in front of a near cloud at %.0f m: grid transmittance drawn %.3f, true %.3f; behind it %.3f, true %.3f%n",
                entry, front, frontTrue, back, backTrue);
        assertTrue(Math.abs(front - frontTrue) <= 0.05 && Math.abs(back - backTrue) <= 0.05, String.format(Locale.ROOT,
                "thin matter on the wrong side of a near volume: %.3f for %.3f in front, %.3f for %.3f behind", front, frontTrue, back, backTrue));
    }

    /**
     * The carve's per-pixel walk on a raid's grid lists (RaidTilesTest raids, the shader's bins, box tests and weights; no densities,
     * so "taken" counts box crossings, each a heroLoad, heroChord and three envelope samples in the shader): list entries read and
     * boxes taken a ray within GRID_CARVE_READS and GRID_CARVE (inside a 300-strike raid, unbounded, a ray read 1601 entries on
     * average, 3426 at most), and the share of rays a bound stops. A ray GRID_CARVE stops draws the cells' blur past the stop beside
     * one in the next tile carved whole: a straight seam on the tile line through a raid's cloud. No ray of a 150-strike raid seen
     * from 400 m, 2 km or the final raid clip's camera 1a stops at either bound; each bin's walk starts at its first volume begun
     * there (HeroTiles.gridLists): read from the list's start, the re-listed ones stopped 48 % of rays inside a 150-strike raid.
     */
    @Test
    void carveWalkCost() throws IOException {
        CarveMirror m = new CarveMirror();
        readsMost = m.readsMost;
        carveMost = m.carveMost;
        Matrix4f far = new Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 8000f).lookAt(0, 0, 0, 0, -0.03f, 1, 0, 1, 0);
        for (int strikes : new int[]{150, 300}) {
            walk(strikes, new net.minecraft.world.phys.Vec3(0, 100, 0), RaidTilesTest.view(), "inside");
            long far2 = walk(strikes, new net.minecraft.world.phys.Vec3(0, 30, -1800), far, "2 km");
            long near400 = walk(strikes, new net.minecraft.world.phys.Vec3(0, 2, -400), new Matrix4f().perspective((float) Math.toRadians(70),
                    16 / 9f, 0.05f, 8000f).lookAt(0, 0, 0, 0, 0.25f, 1, 0, 1, 0), "under the base, 400 m");
            // camera 1a of the final raid clip: 520 m from the raid's centre, 60 m above its ground, looking down into it
            long view1a = walk(strikes, new net.minecraft.world.phys.Vec3(0, 60, -520), new Matrix4f().perspective((float) Math.toRadians(60),
                    16 / 9f, 0.05f, 8000f).lookAt(0, 0, 0, 0, -0.08f, 1, 0, 1, 0), "camera 1a, 520 m");
            if (strikes == 150) assertTrue(far2 == 0 && near400 == 0 && view1a == 0, "rays a bound stops in a 150-strike raid seen from 2 km "
                    + far2 + ", from 400 m " + near400 + ", from camera 1a " + view1a + ": tile seams through its cloud");
        }
        // headers, entries and the boxes taken: bounded at any strike count
        assertTrue(mostReadsAll <= HeroTiles.BINS + 3 * readsMost, "carve texel reads a ray, at most " + mostReadsAll);
    }

    /** Rays a bound stopped (GRID_CARVE_READS or GRID_CARVE). */
    private long walk(int strikes, net.minecraft.world.phys.Vec3 eye, Matrix4f view, String name) {
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        int n = RaidTilesTest.raid(table, strikes, 7, eye);
        HeroTilesAccess.reset();
        HeroTilesAccess.bin(table, n, view, 10, true, false);
        double gridFar = HeroTilesAccess.gridFar();
        if (gridFar <= 0) return 0;
        double growth = Math.log(gridFar) / SLICES;
        Matrix4f inv = new Matrix4f(view).invert();
        Vector3f forward = new Vector3f();
        {
            Vector4f p = new Vector4f(0, 0, 1, 1);
            inv.transform(p);
            forward.set(p.x / p.w, p.y / p.w, p.z / p.w).normalize();
        }
        int base = MushroomField.HERO_ROW * MushroomField.WIDTH * 4, lists = MushroomField.GRID_ROW * MushroomField.WIDTH * 4;
        long rays = 0, reads = 0, takenAll = 0, stops = 0, carveStops = 0, withAny = 0;
        int mostReads = 0, mostTaken = 0;
        for (int py = 0; py < 180; py++)
            for (int px = 0; px < 320; px++) {
                float nx = (px + 0.5f) / 320 * 2 - 1, ny = (py + 0.5f) / 180 * 2 - 1;
                Vector4f p = new Vector4f(nx, ny, 1, 1);
                inv.transform(p);
                Vector3f dir = new Vector3f(p.x / p.w, p.y / p.w, p.z / p.w).normalize();
                double axis = Math.max(dir.dot(forward), 1e-3);
                // the ground at y 0 (eye-relative −eye.y), else the world's far end
                double scene = dir.y < -1e-4 ? -eye.y / dir.y : 1e9;
                double farZ = Math.min(scene * axis, gridFar);
                int last = farZ < Math.exp(growth) ? 0 : Math.min((int) Math.floor(Math.log(farZ) / growth), SLICES - 1);
                int gx = Math.clamp((int) Math.floor((nx * 0.5 + 0.5) * HeroTiles.GRID_TX), 0, HeroTiles.GRID_TX - 1);
                int gy = Math.clamp((int) Math.floor((ny * 0.5 + 0.5) * HeroTiles.GRID_TY), 0, HeroTiles.GRID_TY - 1);
                // texel reads: a header a bin, an entry each (within GRID_CARVE_READS), two box texels a volume taken
                int r = 0, entries = 0, taken = 0;
                boolean stopped = false;
                for (int bin = 0; bin <= last / PER_BIN && !stopped; bin++) {
                    int c = (bin * HeroTiles.GRID_TY + gy) * HeroTiles.GRID_TX + gx;
                    r++;
                    int first = (int) table[lists + c * 4], count = (int) table[lists + c * 4 + 1];
                    for (int i = (int) table[lists + c * 4 + 2]; i < count; i++) {
                        if (entries >= readsMost || taken >= carveMost) {
                            stopped = true;
                            carveStops++;
                            break;
                        }
                        entries++;
                        r++;
                        int x = (int) table[lists + HeroTiles.GRID_HEADER * 4 + first + i];
                        int e = (x & 1023) - 1, s0 = (x >> 10) & 63;
                        if (e < 0 || e >= n || s0 > last || s0 / PER_BIN != bin) continue;
                        int at = base + e * HeroShape.TEXELS * 4;
                        r += 2;
                        double[] sp = box(dir, table, at);
                        double a = Math.max(sp[0], 0), b = Math.min(sp[1], scene);
                        if (b <= a) continue;
                        if (table[at + 31] * (1 - table[at + 47]) <= 0) continue;
                        taken++;
                    }
                }
                rays++;
                if (r > HeroTiles.BINS) withAny++;
                if (stopped) stops++;
                reads += r;
                mostReads = Math.max(mostReads, r);
                mostTaken = Math.max(mostTaken, taken);
                takenAll += taken;
            }
        System.out.printf(Locale.ROOT, "%s, %d strikes: rays %d (%d with grid lists); texel reads a ray mean %.0f, most %d; boxes taken a ray mean"
                        + " %.1f, most %d; rays a bound stops %.1f %% (%d)%n", name, strikes, rays, withAny, (double) reads / rays,
                mostReads, (double) takenAll / rays, mostTaken, 100.0 * stops / rays, carveStops);
        mostReadsAll = Math.max(mostReadsAll, mostReads);
        return carveStops;
    }

    int readsMost, carveMost, mostReadsAll;

    /** pall.glsl pallBox on texels 10 (lo) and 11 (hi) of the row at {@code at}. */
    private static double[] box(Vector3f dir, float[] t, int at) {
        double[] d = {dir.x, dir.y, dir.z}, lo = {t[at + 40], t[at + 41], t[at + 42]}, hi = {t[at + 44], t[at + 45], t[at + 46]};
        double t0 = 0, t1 = Double.MAX_VALUE;
        for (int k = 0; k < 3; k++) {
            double inv = 1.0 / (d[k] == 0 ? 1e-6 : d[k]), a = lo[k] * inv, b = hi[k] * inv;
            t0 = Math.max(t0, Math.min(a, b));
            t1 = Math.min(t1, Math.max(a, b));
        }
        return new double[]{t0, t1};
    }
}
