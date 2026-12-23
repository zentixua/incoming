package ua.zentix.collapseprobe;

import java.util.LinkedHashMap;
import java.util.Map;

/** Buildings of the outside-the-game demo, block for block. */
final class Scenes {
    record Hit(float t, float x, float y, float z, float w, float dx, float dy, float dz) {}
    record Scene(int nx, int ny, int nz, Map<Integer, Mat> vox, Hit[] hits, float dur, float az, float r, float h, float ty) {}

    static final class B {
        final int nx, ny, nz; final Map<Integer, Mat> m = new LinkedHashMap<>();
        B(int x, int y, int z) { nx = x; ny = y; nz = z; }
        void set(int x, int y, int z, Mat v) { m.put(x + nx * (z + nz * y), v); }
        void box(int x0, int y0, int z0, int x1, int y1, int z1, Mat v) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(x, y, z, v);
        }
        Scene scene(float dur, float az, float r, float h, float ty, Hit... hits) { return new Scene(nx, ny, nz, m, hits, dur, az, r, h, ty); }
    }

    static Scene get(String n) {
        return switch (n) {
            case "flats" -> flats().scene(14, -62, 66, 26, 15, new Hit(1, 38.5f, 2, 21.5f, 150, .15f, -.25f, 1));
            case "flats_shahed" -> flats().scene(12, -60, 66, 26, 15, new Hit(1, 36.5f, 18, 21.5f, 50, .1f, -.6f, 1));
            case "wood" -> wood().scene(10, -55, 26, 11, 4, new Hit(1, 24.5f, 1.5f, 23.5f, 4, 0, -1, 0));
            case "bridge" -> bridge().scene(10, -68, 62, 20, 6, new Hit(1, 49.4f, 5, 22.5f, 150, 1, -.3f, .1f));
            case "house" -> house().scene(8, -55, 24, 10, 3, new Hit(1, 24.5f, 3.2f, 24, 50, .3f, -1, .5f));
            default -> tower().scene(12, -22, 62, 22, 16, new Hit(1, 28.5f, 2.5f, 28.5f, 150, -1, -.2f, .1f));
        };
    }

    static B flats() {
        B b = new B(77, 52, 52); int X = 20, Z = 20, W = 37, D = 12;
        for (int s = 0; s < 9; s++) for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            int y = s * 4; boolean ex = x == 0 || x == W - 1, ez = z == 0 || z == D - 1;
            b.set(X + x, y + 3, Z + z, Mat.CONCRETE);
            if (!(ex || ez || x % 6 == 0 || z == 6 && x % 6 != 3)) continue;
            for (int k = 0; k < 3; k++) {
                if (x % 6 == 0 && !ex && !ez && (z == 3 || z == 9) && k < 2) continue;
                boolean win = ez && k == 1 && (x % 6 == 2 || x % 6 == 4);
                b.set(X + x, y + k, Z + z, win ? Mat.GLASS : Mat.BRICK);
            }
        }
        return b;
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
    /** two floors of planks on log posts */
    static B wood() {
        B b = new B(48, 28, 48); int X = 20, Z = 20, W = 9, D = 8;
        for (int s = 0; s < 2; s++) for (int y = s * 4; y < s * 4 + 4; y++) for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            boolean ex = x == 0 || x == W - 1, ez = z == 0 || z == D - 1, post = (ex || x == 4) && (ez || z == 4) || ex && ez;
            if (y == s * 4 + 3) { b.set(X + x, y, Z + z, post || ex || ez ? Mat.LOG : Mat.PLANKS); continue; }
            if (post) b.set(X + x, y, Z + z, Mat.LOG);
            else if ((ex || ez) && !(s == 0 && z == 0 && x == 3 && y < 2)) b.set(X + x, y, Z + z, y == s * 4 + 1 && (ex ? z == 2 || z == 6 : x == 2 || x == 6) ? Mat.GLASS : Mat.PLANKS);
        }
        for (int i = 0; i <= 4; i++) for (int x = -1; x <= W; x++) { b.set(X + x, 8 + i, Z - 1 + i, Mat.PLANKS); b.set(X + x, 8 + i, Z + D - i, Mat.PLANKS); }
        for (int x : new int[]{0, W - 1}) for (int i = 1; i < 4; i++) for (int z = i; z < D - i; z++) b.set(X + x, 8 + i, Z + z, Mat.PLANKS);
        return b;
    }
    static B bridge() {
        B b = new B(100, 34, 44); int Z = 19; int[] P = {14, 32, 50, 68, 84};
        for (int x : P) b.box(x, 0, Z + 1, x + 1, 11, Z + 5, Mat.STONE);
        b.box(14, 12, Z, 85, 12, Z + 6, Mat.CONCRETE); b.box(14, 13, Z, 85, 13, Z, Mat.STONE); b.box(14, 13, Z + 6, 85, 13, Z + 6, Mat.STONE);
        for (int x : P) b.box(x - 1, 11, Z + 1, x + 2, 11, Z + 5, Mat.STONE);
        return b;
    }
    static B tower() {
        B b = new B(90, 60, 80); int X = 22, Z = 26;
        for (int y = 0; y < 38; y++) for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) {
            boolean e = x == 0 || z == 0 || x == 6 || z == 6;
            if (e) b.set(X + x, y, Z + z, y % 7 == 4 && (x == 3 || z == 3) ? Mat.GLASS : Mat.STONE);
            else if (y % 7 == 6) b.set(X + x, y, Z + z, Mat.PLANKS);
        }
        for (int x = -1; x < 8; x++) for (int z = -1; z < 8; z++) {
            b.set(X + x, 38, Z + z, Mat.STONE);
            if ((x == -1 || z == -1 || x == 7 || z == 7) && (x + z) % 2 == 0) b.set(X + x, 39, Z + z, Mat.STONE);
        }
        return b;
    }
}
