package ua.zentix.destruction.client.sweep;

import java.util.TreeMap;

/** Places in a store on the card: what is given back is taken again, the narrowest hole that will do first. No card needed. */
final class Room {
    private final int most;
    /** By where it begins: how long a hole is. */
    private final TreeMap<Integer, Integer> holes = new TreeMap<>();
    /** Nothing lies past it. */
    private int end, taken;

    Room(int most) {
        this.most = most;
    }

    int end() {
        return end;
    }

    int taken() {
        return taken;
    }

    /** Where {@code n} in a row are free now; −1: nowhere, though all holes together may be enough ({@link #pack}). */
    int take(int n) {
        if (n == 0) return 0;
        int at = -1, wide = Integer.MAX_VALUE;
        for (var h : holes.entrySet()) if (h.getValue() >= n && h.getValue() < wide) {
            at = h.getKey();
            wide = h.getValue();
        }
        if (at >= 0) {
            holes.remove(at);
            if (wide > n) holes.put(at + n, wide - n);
        } else {
            if (n > most - end) return -1;
            at = end;
            end += n;
        }
        taken += n;
        return at;
    }

    void back(int at, int n) {
        if (n == 0) return;
        taken -= n;
        var before = holes.floorEntry(at);
        if (before != null && before.getKey() + before.getValue() == at) {
            holes.remove(before.getKey());
            at = before.getKey();
            n += before.getValue();
        }
        Integer after = holes.remove(at + n);
        if (after != null) n += after;
        if (at + n == end) end = at;
        else holes.put(at, n);
    }

    boolean fits(int n) {
        return n <= most - taken;
    }

    /** All that is taken was moved to the beginning, in a row. */
    void pack() {
        holes.clear();
        end = taken;
    }
}
