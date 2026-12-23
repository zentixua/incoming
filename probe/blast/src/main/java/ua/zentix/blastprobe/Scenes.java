package ua.zentix.blastprobe;

import java.util.LinkedHashMap;
import java.util.Map;

/** The filmed places; the house is the one of probe/collapse. */
final class Scenes {
    /** Camera: bearing, distance, height, height of the point it looks at; the charge's place; {@code creeper}: a creeper, else TNT. */
    record Scene(int nx, int ny, int nz, Map<Integer, Mat> vox, float az, float r, float h, float ty, float x, float z, boolean creeper) {}

    static final class B {
        final int nx, ny, nz; final Map<Integer, Mat> m = new LinkedHashMap<>();
        B(int x, int y, int z) { nx = x; ny = y; nz = z; }
        void set(int x, int y, int z, Mat v) { m.put(x + nx * (z + nz * y), v); }
        void box(int x0, int y0, int z0, int x1, int y1, int z1, Mat v) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(x, y, z, v);
        }
        Scene scene(float az, float r, float h, float ty, float x, float z, boolean creeper) { return new Scene(nx, ny, nz, m, az, r, h, ty, x, z, creeper); }
    }

    static Scene get(String n) {
        return switch (n) {
            case "house" -> house().scene(-55, 34, 8, 6, 24.5f, 24, false);
            case "creeper" -> house().scene(-62, 24, 5, 4, 25.6f, 19.2f, true);
            default -> new B(48, 24, 48).scene(-60, 32, 5, 7, 24.5f, 24.5f, false);
        };
    }

    static B house() {
        B b = new B(48, 24, 48); int X = 20, Z = 20, W = 9, D = 8;
        for (int y = 0; y < 4; y++) for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            if (x != 0 && z != 0 && x != W - 1 && z != D - 1) continue;
            boolean win = (y == 1 || y == 2) && ((z == 0 || z == D - 1) && (x == 2 || x == 6) || (x == 0 || x == W - 1) && (z == 3 || z == 4));
            if (z == 0 && x == 4 && y < 2) continue;
            b.set(X + x, y, Z + z, win ? Mat.GLASS : Mat.BRICK);
        }
        b.box(X, 4, Z, X + W - 1, 4, Z + D - 1, Mat.PLANKS);
        for (int i = 0; i <= 4; i++) for (int x = -1; x <= W; x++) { b.set(X + x, 4 + i, Z - 1 + i, Mat.ROOF); b.set(X + x, 4 + i, Z + D - i, Mat.ROOF); }
        for (int x : new int[]{0, W - 1}) for (int i = 1; i < 4; i++) for (int z = i; z < D - i; z++) b.set(X + x, 4 + i, Z + z, Mat.BRICK);
        return b;
    }
}
