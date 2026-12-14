package ua.zentix.incoming.client.fx.probe;

/**
 * The light sweep's grid ({@code sweep.csh}, smoke-options section 2: deep opacity maps): a box over the matter whose w axis
 * runs toward the light, with columns stepped from the light's end. Minecraft-free so the geometry is tested.
 */
public final class SweepGrid {
    private SweepGrid() {}

    /** An orthonormal basis (columns u, v, w, column-major as GLSL's mat3) whose w is the direction (x, y, z) normalised. */
    public static void basis(double x, double y, double z, float[] out) {
        double n = Math.sqrt(x * x + y * y + z * z);
        double wx = x / n, wy = y / n, wz = z / n;
        double rx = 0, ry = 1, rz = 0;
        if (Math.abs(wy) > 0.99) {
            rx = 1;
            ry = 0;
        }
        // u = ref x w, v = w x u
        double ux = ry * wz - rz * wy, uy = rz * wx - rx * wz, uz = rx * wy - ry * wx;
        double un = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= un;
        uy /= un;
        uz /= un;
        double vx = wy * uz - wz * uy, vy = wz * ux - wx * uz, vz = wx * uy - wy * ux;
        float[] b = {(float) ux, (float) uy, (float) uz, (float) vx, (float) vy, (float) vz, (float) wx, (float) wy, (float) wz};
        System.arraycopy(b, 0, out, 0, 9);
    }

    /** The box (lo xyz, hi xyz) in the basis, padded by a metre: low corner and extent per axis. */
    public static void bounds(double[] box, float[] basis, float[] lo, float[] size) {
        for (int a = 0; a < 3; a++) {
            double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE;
            for (int c = 0; c < 8; c++) {
                double x = box[(c & 1) == 0 ? 0 : 3], y = box[(c & 2) == 0 ? 1 : 4], z = box[(c & 4) == 0 ? 2 : 5];
                double d = x * basis[3 * a] + y * basis[3 * a + 1] + z * basis[3 * a + 2];
                mn = Math.min(mn, d);
                mx = Math.max(mx, d);
            }
            lo[a] = (float) (mn - 1);
            size[a] = (float) Math.max(mx - mn + 2, 1);
        }
    }

    /**
     * The march's read offset toward the light, as a share of the grid's extent along it (deep opacity maps' bias): the
     * larger of one grid cell along the light and the read level's cell. A sweep reads the smooth matter at that level and
     * between cell centres, so a dense cap's own matter, smeared by that much, lay over its lit face; read this far toward the
     * light, only the skin within that reach of the lit face is lit and every point deeper keeps the column's depth past it.
     */
    public static float bias(float[] size, int across, int along) {
        double cell = Math.max(Bricks.cell(level(size, across, along)), size[2] / along);
        return (float) Math.min(cell / size[2], 1);
    }

    /** The bricks' level whose cell is nearest the grid's cell (finer matter arrives there by restriction). */
    public static int level(float[] size, int across, int along) {
        double cell = Math.max(Math.max(size[0], size[1]) / across, size[2] / along);
        return Math.clamp(Math.round(Math.log(Math.max(cell, 0.5) / 0.5) / Math.log(2)), 0, Bricks.TOP);
    }
}
