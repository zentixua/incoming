package ua.zentix.laws.trial;

import ua.zentix.laws.core.Journal;

import java.io.ByteArrayOutputStream;
import java.util.*;

/** A made-up disk. Each thing that becomes sure is one write, and the power may go before any of them; of what was added and not made sure any first part may be there. */
final class Drive implements Journal.Disk {
    static final class Cut extends RuntimeException { Cut() { super(null, null, false, false); } }
    private final Map<String, byte[]> files = new HashMap<>();
    private final ByteArrayOutputStream waits = new ByteArrayOutputStream();
    /** Writes done; the power goes before this one. */
    int writes, cut = Integer.MAX_VALUE;
    /** CONTROL: what was added is made sure only with the next record, or never before a chunk. */
    boolean lax;

    private void write() { if (writes + 1 >= cut) throw new Cut(); writes++; }
    @Override public byte[] read(String f) { return files.get(f); }
    @Override public void replace(String f, byte[] b) { write(); if (f.equals("log")) waits.reset(); files.put(f, b); }
    @Override public void add(byte[] b) { waits.writeBytes(b); }
    @Override public void sure() { if (lax) return; flush(); }
    void flush() { write(); files.put("log", joined(waits.size())); waits.reset(); }
    private byte[] joined(int of) { byte[] a = files.getOrDefault("log", new byte[0]), b = Arrays.copyOf(a, a.length + of); System.arraycopy(waits.toByteArray(), 0, b, a.length, of); return b; }

    /** The power was gone: what is left. */
    void again(Random r) { files.put("log", joined(waits.size() == 0 ? 0 : r.nextInt(waits.size() + 1))); waits.reset(); cut = Integer.MAX_VALUE; }
    long size(String prefix) { return files.entrySet().stream().filter(e -> e.getKey().startsWith(prefix)).mapToLong(e -> e.getValue().length).sum(); }
}
