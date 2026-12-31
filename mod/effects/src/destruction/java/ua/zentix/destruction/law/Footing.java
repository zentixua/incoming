package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Arrays;

/**
 * By which bond every block of a {@link Frame} hangs together with what holds it: a tree from the ground up. A cut takes from the tree what was over it, and that alone looks for another way down beside it; all
 * else hangs together as it did. Asked of the whole building after each cut, it was gone through twice in every step of a fall. The adoption of orphans in a search tree (Boykov and Kolmogorov 2004).
 */
final class Footing {
    private final Frame f;
    /** The bond towards the ground, -1 for what is held itself or by nothing. */
    private int[] by;
    private boolean[] lost;
    /** Blocks looked at by the last call. */
    int asked;

    Footing(Frame f) {
        this.f = f;
        by = f.store.ints(f.n);
        lost = f.store.marks(f.n);
    }

    /** {@link Frame#leave}. */
    void leave() {
        f.store.back(by, lost);
        by = null;
        lost = null;
    }

    /** From the beginning. What has no way to the ground, in the order of its numbers. */
    int[] all() {
        Arrays.fill(by, 0, f.n, -1);
        Arrays.fill(lost, 0, f.n, true);
        IntArrayList q = Scratch.own().list(0);
        for (int i = 0; i < f.n; i++) if (f.here[i] && f.fixed[i]) {
            lost[i] = false;
            q.add(i);
        }
        climb(q);
        asked = f.n;
        IntArrayList none = new IntArrayList();
        for (int i = 0; i < f.n; i++) if (lost[i]) {
            lost[i] = false;
            if (f.here[i]) none.add(i);
        }
        return none.toIntArray();
    }

    /** The same after these have lost a bond or are gone; what had no way before has been taken since. */
    int[] lost(IntArrayList changed) {
        IntArrayList out = new IntArrayList(), q = new IntArrayList(), none = new IntArrayList();
        for (int c = 0; c < changed.size(); c++) {
            int i = changed.getInt(c);
            if (!f.here[i] || by[i] >= 0 && !f.on[by[i]]) lose(i, out);
        }
        for (int c = 0; c < out.size(); c++) {
            int i = out.getInt(c);
            for (int k = f.first[i]; k < f.first[i + 1]; k++) if (by[other(f.bonds[k], i)] == f.bonds[k]) lose(other(f.bonds[k], i), out);
            by[i] = -1;
        }
        for (int c = 0; c < out.size(); c++) {
            int i = out.getInt(c);
            for (int k = f.first[i]; f.here[i] && k < f.first[i + 1]; k++) if (f.on[f.bonds[k]] && !lost[other(f.bonds[k], i)]) {
                by[i] = f.bonds[k];
                q.add(i);
                break;
            }
        }
        for (int c = 0; c < q.size(); c++) lost[q.getInt(c)] = false;
        climb(q);
        asked = out.size();
        for (int c = 0; c < out.size(); c++) {
            int i = out.getInt(c);
            if (lost[i] && f.here[i]) none.add(i);
            lost[i] = false;
        }
        int[] all = none.toIntArray();
        Arrays.sort(all);
        return all;
    }

    /** From these on to all that is lost and hangs together with them. */
    private void climb(IntArrayList q) {
        for (int c = 0; c < q.size(); c++) {
            int i = q.getInt(c);
            for (int k = f.first[i]; k < f.first[i + 1]; k++) {
                int e = f.bonds[k];
                if (!f.on[e]) continue;
                int j = other(e, i);
                if (!lost[j] || !f.here[j]) continue;
                lost[j] = false;
                by[j] = e;
                q.add(j);
            }
        }
    }

    private int other(int e, int i) {
        return f.a[e] == i ? f.b[e] : f.a[e];
    }

    private void lose(int i, IntArrayList out) {
        if (lost[i]) return;
        lost[i] = true;
        out.add(i);
    }
}
