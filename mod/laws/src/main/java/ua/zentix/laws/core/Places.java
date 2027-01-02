package ua.zentix.laws.core;

import java.util.Arrays;

/** A number for each of some places of a chunk, in the order in which they were first asked for. One is used again and again: for a thousand places in a chunk it costs some nanoseconds each. */
final class Places {
    private int[] keys = new int[64], numbers = new int[64];
    /** The places by their number. */
    int[] in = new int[32];
    int count;

    void clear() { Arrays.fill(keys, 0); count = 0; }

    int of(int place) {
        if (2 * count >= keys.length) grow();
        int i = slot(place);
        if (keys[i] != 0) return numbers[i];
        keys[i] = place + 1;
        in[count] = place;
        return numbers[i] = count++;
    }
    /** Below nought: it was never asked for. */
    int find(int place) { int i = slot(place); return keys[i] == 0 ? -1 : numbers[i]; }
    private int slot(int place) { int m = keys.length - 1, i = (place * 0x9E3779B9 >>> 7) & m; while (keys[i] != 0 && keys[i] != place + 1) i = i + 1 & m; return i; }
    private void grow() {
        keys = new int[2 * keys.length];
        numbers = new int[keys.length];
        in = Arrays.copyOf(in, keys.length / 2);
        for (int k = 0; k < count; k++) { int i = slot(in[k]); keys[i] = in[k] + 1; numbers[i] = k; }
    }
}
