package ua.zentix.destruction.run;

import java.util.Arrays;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Bytes of one tick of an event: whole numbers of changing length, single bits, packed vectors. Writes or reads. */
final class Wire {
    byte[] data;
    int at;
    private int bit, bits;

    Wire() {
        data = new byte[1024];
    }

    Wire(byte[] data) {
        this.data = data;
    }

    byte[] done() {
        flush();
        return Arrays.copyOf(data, at);
    }

    void put(int b) {
        if (at == data.length) data = Arrays.copyOf(data, at * 2);
        data[at++] = (byte) b;
    }

    int get() {
        // a short packet must not end in an endless read
        if (at >= data.length) throw new IllegalStateException("packet too short");
        return data[at++] & 255;
    }

    boolean more() {
        return at < data.length;
    }

    void number(int v) {
        while ((v & ~127) != 0) {
            put(v & 127 | 128);
            v >>>= 7;
        }
        put(v);
    }

    int number() {
        int v = 0;
        for (int s = 0; s < 35; s += 7) {
            int b = get();
            v |= (b & 127) << s;
            if ((b & 128) == 0) return v;
        }
        throw new IllegalStateException("number too long");
    }

    /** A count of things that follow; larger than {@code most} is a broken packet. */
    int count(int most) {
        int n = number();
        if (n < 0 || n > most) throw new IllegalStateException("count " + n);
        return n;
    }

    void signed(int v) {
        number(v << 1 ^ v >> 31);
    }

    int signed() {
        int v = number();
        return v >>> 1 ^ -(v & 1);
    }

    /** The low {@code n} bits of {@code v}; {@link #flush} ends a row of them. */
    void bits(int v, int n) {
        for (int i = n - 1; i >= 0; i--) {
            bit = bit << 1 | v >> i & 1;
            if (++bits == 8) {
                put(bit);
                bit = bits = 0;
            }
        }
    }

    void flush() {
        while (bits != 0) bits(0, 1);
    }

    int bits(int n) {
        int v = 0;
        for (int i = 0; i < n; i++) {
            if (bits == 0) {
                bit = get();
                bits = 8;
            }
            v = v << 1 | bit >> --bits & 1;
        }
        return v;
    }

    void align() {
        bits = 0;
    }

    /** Place from the origin to 1/64 block. */
    void place(Vector3f p) {
        signed(Math.round(p.x * 64));
        signed(Math.round(p.y * 64));
        signed(Math.round(p.z * 64));
    }

    void place(Vector3f out, boolean read) {
        out.set(signed() / 64f, signed() / 64f, signed() / 64f);
    }

    /** Speed or spin in three bytes, finer when slow: up to 60. */
    void speed(Vector3f v) {
        put(squeeze(v.x));
        put(squeeze(v.y));
        put(squeeze(v.z));
    }

    void speed(Vector3f out, boolean read) {
        out.set(swell((byte) get()), swell((byte) get()), swell((byte) get()));
    }

    private static int squeeze(float v) {
        return Math.round(Math.copySign((float) Math.sqrt(Math.min(1, Math.abs(v) / 60)) * 127, v));
    }

    private static float swell(byte b) {
        float s = b / 127f;
        return Math.copySign(s * s * 60, s);
    }

    /** Turn in four bytes: the largest of its four numbers is left out. */
    void turn(Quaternionf q) {
        float[] v = {q.x, q.y, q.z, q.w};
        int big = 0;
        for (int i = 1; i < 4; i++) if (Math.abs(v[i]) > Math.abs(v[big])) big = i;
        int all = big;
        for (int i = 0; i < 4; i++) if (i != big) all = all << 10 | Math.min(1023, Math.max(0, Math.round((v[i] * Math.signum(v[big]) * (float) Math.sqrt(2) + 1) * 511.5f)));
        for (int i = 24; i >= 0; i -= 8) put(all >>> i);
    }

    void turn(Quaternionf out, boolean read) {
        int all = get() << 24 | get() << 16 | get() << 8 | get(), big = all >>> 30, s = 20;
        float[] v = new float[4];
        float sum = 0;
        for (int i = 0; i < 4; i++) if (i != big) {
            v[i] = ((all >>> s & 1023) / 511.5f - 1) / (float) Math.sqrt(2);
            sum += v[i] * v[i];
            s -= 10;
        }
        v[big] = (float) Math.sqrt(Math.max(0, 1 - sum));
        out.set(v[0], v[1], v[2], v[3]).normalize();
    }
}
