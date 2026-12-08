package ua.zentix.incoming.client.far;

/** TEMPORARY diagnostic (launch-trail-1208), never committed: modes from the file /tmp/ribbondiag (an int bit mask). */
public final class RibbonDiag {
    public static final int TINT = 1, NO_SUN = 2, NO_BLOB = 4, NO_STRIP = 8, NO_NOISE = 16, SOLID = 32, PROBE = 64;
    private static volatile int mode;
    private static long checked;
    static boolean inBlob;
    static int piece;
    public static int hairpins, elbows, tapers, mitres;
    private static long logged;
    static int frames;

    public static void tick() {
        long now = System.nanoTime();
        frames++;
        if ((mode() & 128) != 0) ua.zentix.incoming.Incoming.LOG.info("RIBBONDIAG frame {} alt {}", frames, (frames & 1) != 0);
        if (now - logged > 1_000_000_000L) {
            logged = now;
            if (mode() != 0) {
                StringBuilder b = new StringBuilder("RIBBONDIAG mitres " + mitres + " hairpins " + hairpins + " elbows " + elbows + " tapers " + tapers + " |");
                for (int k = 0; k < WORST.length; k++) b.append(' ').append(NAMES[k]).append(String.format(java.util.Locale.ROOT, " %.3f", WORST[k]));
                b.append(String.format(java.util.Locale.ROOT, " | blobs %d blobShare %.1f stripShare %.1f", blobs, blobSum, stripSum));
                ua.zentix.incoming.Incoming.LOG.info("{}", b);
                java.util.Arrays.fill(WORST, 0);
            }
        }
        hairpins = elbows = tapers = mitres = 0;
        if (now - logged < 1000) { blobs = 0; blobSum = stripSum = 0; }
    }

    private RibbonDiag() {}

    private static final float[] PREV = new float[32];
    private static boolean has;
    private static int prevLb;
    /** worst mismatch at shared nodes: tau, share, sun away, sun across, sun along, scale, along, r, soft, unfold, ticks, sparse; joined count, pieces */
    static final double[] WORST = new double[14];
    static final String[] NAMES = {"tau", "share", "sunAway", "sunAcross", "sunAlong", "scale", "along", "r", "soft", "unfold", "ticks", "sparse", "joined", "pieces"};

    static void node(float[] c, double tauA, double tauB, float sa, float sb, int la, int lb, float scA, float scB, float alA, float alB, float rA,
                     float rB, float soft, float ka, float kb, float tA, float tB, float spA, float spB) {
        WORST[13]++;
        if (has) {
            double d = Math.abs(c[0] - PREV[9]) + Math.abs(c[1] - PREV[10]) + Math.abs(c[2] - PREV[11]) + Math.abs(c[3] - PREV[6]) + Math.abs(c[4] - PREV[7])
                    + Math.abs(c[5] - PREV[8]);
            double size = Math.abs(c[0] - c[3]) + Math.abs(c[1] - c[4]) + Math.abs(c[2] - c[5]);
            if (d < 1e-3 * size) {
                WORST[12]++;
                put(0, Math.abs(tauA - PREV[12]) / Math.max(1e-6, Math.max(tauA, PREV[12])));
                put(1, Math.abs(sa - PREV[13]));
                put(2, Math.abs(sb(la, 8) - sb(prevLb, 8)));
                put(3, Math.abs(sb(la, 16) - sb(prevLb, 16)));
                put(4, Math.abs(sb(la, 24) - sb(prevLb, 24)));
                put(5, Math.abs(scA - PREV[15]));
                put(6, Math.abs(alA - PREV[16]));
                put(7, Math.abs(rA - PREV[17]));
                put(8, Math.abs(soft - PREV[18]) / Math.max(1e-6, soft));
                put(9, Math.abs(ka - PREV[19]));
                put(10, Math.abs(tA - PREV[20]));
                put(11, Math.abs(spA - PREV[21]));
            }
        }
        System.arraycopy(c, 0, PREV, 0, 12);
        PREV[12] = (float) tauB;
        PREV[13] = sb;
        prevLb = lb;
        PREV[15] = scB;
        PREV[16] = alB;
        PREV[17] = rB;
        PREV[18] = soft;
        PREV[19] = kb;
        PREV[20] = tB;
        PREV[21] = spB;
        has = true;
    }

    private static int sbi(int w, int shift) {
        return (byte) (w >>> shift & 0xFF);
    }

    private static double sb(int w, int shift) {
        return sbi(w, shift) / 127.0;
    }

    static double blobSum, stripSum;
    static int blobs;

    static void blob(double share, double strip) {
        blobSum += share;
        stripSum += strip;
        if (share > 0.05) blobs++;
    }

    private static void put(int k, double v) {
        if (v > WORST[k]) WORST[k] = v;
    }

    public static int mode() {
        long now = System.nanoTime();
        if (now - checked > 500_000_000L) {
            checked = now;
            try {
                java.nio.file.Path p = java.nio.file.Path.of("/tmp/ribbondiag");
                mode = java.nio.file.Files.exists(p) ? Integer.parseInt(java.nio.file.Files.readString(p).trim()) : 0;
            } catch (Exception e) {
                mode = 0;
            }
        }
        return mode;
    }

    public static boolean on(int bit) {
        int m = mode();
        if ((m & 128) != 0 && (bit & (1 | 2 | 4 | 8 | 16 | 256 | 512)) != 0) {
            if ((frames & 1) == 0) return false;
        }
        return (m & bit) != 0;
    }
}
