package ua.zentix.laws.core;

import java.io.*;
import java.util.zip.*;

/** Small helps for what is written down. */
final class Bytes {
    private Bytes() {}

    interface Writes { void to(DataOutput o) throws IOException; }
    interface Reads<T> { T from(DataInput i) throws IOException; }

    static byte[] of(Writes w) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try { w.to(new DataOutputStream(b)); } catch (IOException e) { throw new UncheckedIOException(e); }
        return b.toByteArray();
    }

    static <T> T from(byte[] b, Reads<T> r) {
        try { return r.from(new DataInputStream(new ByteArrayInputStream(b))); } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    static byte[] packed(byte[] b) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        Deflater d = new Deflater(Deflater.BEST_SPEED);
        try (DeflaterOutputStream z = new DeflaterOutputStream(o, d)) { z.write(b); } catch (IOException e) { throw new UncheckedIOException(e); } finally { d.end(); }
        return o.toByteArray();
    }

    static byte[] unpacked(byte[] b) {
        try (InflaterInputStream z = new InflaterInputStream(new ByteArrayInputStream(b))) { return z.readAllBytes(); } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** Blocks as runs of the same. */
    static void blocks(DataOutput o, short[] b) throws IOException {
        o.writeInt(b.length);
        for (int i = 0, k; i < b.length; i = k) { for (k = i; k < b.length && b[k] == b[i]; ) k++; o.writeInt(k - i); o.writeShort(b[i]); }
    }

    static short[] blocks(DataInput i) throws IOException {
        short[] b = new short[i.readInt()];
        for (int k = 0; k < b.length; ) { int n = i.readInt(); short s = i.readShort(); java.util.Arrays.fill(b, k, k += n, s); }
        return b;
    }

    static void longs(DataOutput o, long[] b) throws IOException { o.writeInt(b.length); for (long v : b) o.writeLong(v); }
    static long[] longs(DataInput i) throws IOException { long[] b = new long[i.readInt()]; for (int k = 0; k < b.length; k++) b[k] = i.readLong(); return b; }
}
