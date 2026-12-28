package ua.zentix.destruction.client.sweep;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.jetbrains.annotations.Nullable;

/** The faces of a block's model with fewer of them: a pane is fourteen quads where eight show the same. */
final class Quads {
    /** Numbers a corner in the game's own layout: place, colour, place in the atlas, light, normal. */
    private static final int WORDS = 8, U = 4;
    /** Narrower than this a face of a block some three pixels large is never seen, blocks. */
    private static final float THIN = .2f;
    /** Corners closer than this are one, blocks; and in the atlas, of a texture's width: the game draws each face in a little from its edges there. */
    private static final float NEAR = 1e-3f, TEXEL = .01f;

    private Quads() {}

    static boolean thin(BakedQuad q) {
        int[] v = q.getVertices();
        return Math.min(length(v, 0, 1), length(v, 1, 2)) < THIN;
    }

    private static float at(int[] v, int corner, int k) {
        return Float.intBitsToFloat(v[(corner & 3) * WORDS + k]);
    }

    private static float length(int[] v, int a, int b) {
        float x = at(v, a, 0) - at(v, b, 0), y = at(v, a, 1) - at(v, b, 1), z = at(v, a, 2) - at(v, b, 2);
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    /** Faces that go on into each other, place and picture alike, as one. */
    static List<BakedQuad> joined(List<BakedQuad> quads) {
        if (quads.size() < 2) return quads;
        List<BakedQuad> out = new ArrayList<>(quads);
        for (int i = 0; i < out.size(); i++) for (int j = i + 1; j < out.size(); j++) {
            BakedQuad both = join(out.get(i), out.get(j));
            if (both == null) continue;
            out.set(i, both);
            out.remove(j);
            // the larger one may go on into one looked at before
            j = i;
        }
        return out;
    }

    static @Nullable BakedQuad join(BakedQuad a, BakedQuad b) {
        if (a.getDirection() != b.getDirection() || a.getSprite() != b.getSprite() || a.getTintIndex() != b.getTintIndex() || a.isShade() != b.isShade() || a.hasAmbientOcclusion() != b.hasAmbientOcclusion()) return null;
        float u = (a.getSprite().getU1() - a.getSprite().getU0()) * TEXEL, v = (a.getSprite().getV1() - a.getSprite().getV0()) * TEXEL;
        int[] all = join(a.getVertices(), b.getVertices(), u, v);
        return all == null ? null : new BakedQuad(all, a.getTintIndex(), a.getDirection(), a.getSprite(), a.isShade(), a.hasAmbientOcclusion());
    }

    /** {@code u}, {@code v}: closer than this in the atlas is the same place. */
    static int @Nullable [] join(int[] p, int[] q, float u, float v) {
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) {
            // the edge from i of the one is that from j of the other, run the other way
            if (!same(p, i, q, j + 1, u, v) || !same(p, i + 1, q, j, u, v)) continue;
            if (!on(p, i + 3, i, q, j + 2, u, v) || !on(p, i + 2, i + 1, q, j + 3, u, v)) continue;
            int[] all = p.clone();
            System.arraycopy(q, (j + 2 & 3) * WORDS, all, i * WORDS, WORDS);
            System.arraycopy(q, (j + 3 & 3) * WORDS, all, (i + 1 & 3) * WORDS, WORDS);
            return all;
        }
        return null;
    }

    private static boolean same(int[] p, int i, int[] q, int j, float u, float v) {
        for (int k = 0; k < 3; k++) if (Math.abs(at(p, i, k) - at(q, j, k)) > NEAR) return false;
        return p[(i & 3) * WORDS + 3] == q[(j & 3) * WORDS + 3] && Math.abs(at(p, i, U) - at(q, j, U)) < u && Math.abs(at(p, i, U + 1) - at(q, j, U + 1)) < v
                && p[(i & 3) * WORDS + 6] == q[(j & 3) * WORDS + 6];
    }

    /** Whether the way from a corner to the shared one goes straight on to the far corner of the other, and the picture at the same pace. */
    private static boolean on(int[] p, int from, int by, int[] q, int to, float u, float v) {
        float one = length(p, from, by), x = 0;
        for (int k = 0; k < 3; k++) x += (at(q, to, k) - at(p, by, k)) * (at(q, to, k) - at(p, by, k));
        float more = (float) Math.sqrt(x) / one;
        if (!(one > NEAR) || more * one <= NEAR) return false;
        for (int k = 0; k < 3; k++) if (Math.abs(at(p, by, k) + (at(p, by, k) - at(p, from, k)) * more - at(q, to, k)) > NEAR) return false;
        for (int k = 0; k < 2; k++) if (Math.abs(at(p, by, U + k) + (at(p, by, U + k) - at(p, from, U + k)) * more - at(q, to, U + k)) > (k == 0 ? u : v) * 4) return false;
        return true;
    }
}
