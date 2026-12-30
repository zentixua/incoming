package ua.zentix.matter;

import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Whose dust is where, and which way the air goes. The dust of one giver is told from all other by its colour, which the solver carries along and the flow does not know of: but for the rounding of the last bit a run dyed is the same run.
 */
final class LabAir {
    private LabAir() {}

    /** Heights over the ground the samples are of, m; places across and their distance, m; numbers of a place: soot, fine, coarse, mist, thrown, dyed red, dyed blue, air east, up, south, cells' width. */
    static final float[] HIGH = {4, 12, 28, 60, 120, 250, 500, 1000}; static final int SIDE = 128, OF = 11; static final float APART = 64;

    /** The giver of an emitter of the cloud ({@code Mushroom}), by its seed and kind. */
    static String giver(Emitter e) {
        String kind = e.dust().name(); long s = e.seed();
        return kind.equals("nitrogen") ? "gas" : kind.equals("cap") || kind.equals("grey") ? "cap" : s == 4 ? "soil" : e.uneven() == .2 || s >= 700 ? "stem" : s >= 60 && s < 100 && e.uneven() == .6 ? "bank" : "other";
    }

    private static Dust dyed(Dust d, String giver, String[] dye) { return new Dust(d.name(), giver.equals(dye[0]) ? 1 : 0, dye.length > 1 && giver.equals(dye[1]) ? 1 : 0, d.white(), d.warms(), d.damp(), d.heavy()); }

    /** The same source, the dust of giver {@code dye[0]} red, of {@code dye[1]} blue, of all others black. */
    static MatterSource dyed(MatterSource s, String[] dye) {
        List<Emitter> all = new ArrayList<>(); for (Emitter e : s.emitters()) all.add(new Emitter(e.total(), e.keys(), dyed(e.dust(), giver(e), dye), e.uneven(), e.seed()));
        // the ground's own kinds stay, for the land is asked by them; only what the front makes of them has the dye
        Front w = s.wave(); return new MatterSource(all, w == null ? null : w.of(w.dusts().stream().map(d -> dyed(d, "wave", dye)).toList()));
    }

    /** Appends the air round ({@code x}, {@code z}) at the moment: its second, then {@link #HIGH} by south by east. */
    static void write(MatterEngine e, float t, float x, float base, float z, File to) throws IOException {
        FloatBuffer u = LabMushroom.volume(e.u), m = LabMushroom.volume(e.m), n = LabMushroom.volume(e.n); int P = MatterEngine.PAD, w = e.ax * P, h = e.ay * P;
        java.util.Map<Long, Brick> at = new java.util.HashMap<>(); for (Brick b : e.grid.at) if (b != null) at.put(key(b.level, b.x, b.y, b.z), b);
        ByteBuffer out = ByteBuffer.allocate(4 + 4 * OF * HIGH.length * SIDE * SIDE).order(ByteOrder.LITTLE_ENDIAN); out.putFloat(t);
        for (float high : HIGH) for (int j = 0; j < SIDE; j++) for (int i = 0; i < SIDE; i++) {
            float px = x + (i + .5f - SIDE / 2f) * APART, py = base + high, pz = z + (j + .5f - SIDE / 2f) * APART; Brick b = null; int cx = 0, cy = 0, cz = 0;
            for (int l = 0; l < MatterGrid.LEVELS && b == null; l++) { cx = (int) Math.floor(px / MatterGrid.ACROSS[l]); cy = (int) Math.floor(py / MatterGrid.UP[l]); cz = (int) Math.floor(pz / MatterGrid.ACROSS[l]); b = at.get(key(l, cx >> 4, cy >> 4, cz >> 4)); }
            if (b == null) { for (int k = 0; k < 10; k++) out.putFloat(k >= 7 ? Float.NaN : 0); out.putFloat(0); continue; }
            int c = 4 * (((b.slot / (e.ax * e.ay) * P + (cz & 15) + 1) * h + b.slot / e.ax % e.ay * P + (cy & 15) + 1) * w + b.slot % e.ax * P + (cx & 15) + 1);
            for (int k = 0; k < 3; k++) out.putFloat(m.get(c + k)); for (int k = 0; k < 4; k++) out.putFloat(n.get(c + k)); for (int k = 0; k < 3; k++) out.putFloat(u.get(c + k)); out.putFloat(MatterGrid.ACROSS[b.level]);
        }
        try (RandomAccessFile f = new RandomAccessFile(to, "rw")) { f.seek(f.length()); f.write(out.array()); }
    }

    private static long key(int l, int x, int y, int z) { return ((long) l << 57) ^ ((x & 0x7ffffL) << 38) ^ ((y & 0x7ffffL) << 19) ^ (z & 0x7ffffL); }
}
