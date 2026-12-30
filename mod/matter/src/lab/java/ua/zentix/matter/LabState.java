package ua.zentix.matter;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.zip.Deflater;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** The engine at one moment in a file: look changes need no new simulation. A loaded state can also go on. */
final class LabState {
    private LabState() {}
    private static final int GIVERS = 0x47495646;

    record Head(String scene, int slots) {}
    private record Part(int texture, int format, int type, int bytes) {}

    private static Part[] parts(MatterEngine e) {
        int h = GL30C.GL_HALF_FLOAT, c = GL11C.GL_RGBA;
        return new Part[]{new Part(e.u, c, h, 8), new Part(e.m, c, h, 8), new Part(e.p, GL11C.GL_RED, GL11C.GL_FLOAT, 4), new Part(e.a, c, GL11C.GL_UNSIGNED_BYTE, 4), new Part(e.page, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_SHORT, 2),
            new Part(e.picture.carried[0], c, h, 8), new Part(e.picture.carried[1], c, h, 8), new Part(e.n, c, h, 8), new Part(e.picture.carried[2], c, h, 8), new Part(e.picture.carried[3], c, h, 8), new Part(e.picture.carried[4], c, h, 8)};
    }

    /** Layers of the texture that belong to the levels in use: a state of the usual levels is the same whatever others there may be. */
    private static int[] size(MatterEngine e, int t) { int[] s = size(t); if (t == e.page) s[2] = MatterEngine.PAGE_Z * e.grid.deep; return s; }

    private static int[] size(int t) {
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, t); int[] s = new int[3], w = {GL11C.GL_TEXTURE_WIDTH, GL11C.GL_TEXTURE_HEIGHT, GL12C.GL_TEXTURE_DEPTH};
        for (int i = 0; i < 3; i++) s[i] = GL11C.glGetTexLevelParameteri(GL12C.GL_TEXTURE_3D, 0, w[i]);
        return s;
    }

    static void save(MatterEngine e, String scene, File to) throws IOException {
        GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, 1);
        try (DataOutputStream o = new DataOutputStream(new GZIPOutputStream(new FileOutputStream(to), 1 << 16) {{ def.setLevel(Deflater.BEST_SPEED); }})) {
            o.writeUTF(scene); o.writeInt(e.grid.deep > MatterGrid.SHALLOW ? -e.grid.slots : e.grid.slots); o.writeFloat(e.time); o.writeInt(e.total);
            for (int k = 0; k < 3 * e.grid.deep; k++) o.writeInt(e.low[k]);
            for (Brick b : e.grid.at) { o.writeBoolean(b != null); if (b != null) for (int v : new int[]{b.level, b.x, b.y, b.z, b.born, b.idle, b.smooth}) o.writeInt(v); }
            for (int b : new int[]{e.bricks, e.lists}) { ByteBuffer d = BufferUtils.createByteBuffer(e.grid.slots * (b == e.bricks ? MatterGrid.WORDS : 1) * 4); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, b); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, d); write(o, d); }
            for (Part p : parts(e)) { int[] s = size(p.texture), of = size(e, p.texture); ByteBuffer d = BufferUtils.createByteBuffer(s[0] * s[1] * s[2] * p.bytes); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, p.format, p.type, d); write(o, d.slice(0, of[0] * of[1] * of[2] * p.bytes)); }
            o.writeInt(e.steps); o.writeDouble(e.topSpeed); o.writeFloat(e.tight); for (double v : e.picture.turns()) o.writeDouble(v); o.writeInt(GIVERS); e.keep(o);
        }
        if (e.picture.grains.on()) grains(e.picture.grains, new File(to + ".grains"));
    }

    /** The grains near the eye beside the state, in a file of their own: a state without them is as good. */
    private static void grains(Grains g, File to) throws IOException {
        try (DataOutputStream o = new DataOutputStream(new FileOutputStream(to))) { for (double v : g.alive()) o.writeDouble(v); ByteBuffer d = BufferUtils.createByteBuffer(g.bytes()); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, g.buffer()); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, d); write(o, d); }
    }

    private static void write(DataOutputStream o, ByteBuffer d) throws IOException { byte[] b = new byte[d.capacity()]; d.get(0, b); o.write(b); }
    private static ByteBuffer read(DataInputStream i, int n) throws IOException { byte[] b = new byte[n]; i.readFully(b); ByteBuffer d = BufferUtils.createByteBuffer(n); d.put(0, b); return d; }

    static Head head(File from) throws IOException {
        try (DataInputStream i = new DataInputStream(new GZIPInputStream(new FileInputStream(from), 1 << 16))) { return new Head(i.readUTF(), Math.abs(i.readInt())); }
    }

    static void load(MatterEngine e, File from) throws IOException {
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 1);
        try (DataInputStream i = new DataInputStream(new GZIPInputStream(new FileInputStream(from), 1 << 16))) {
            i.readUTF(); int slots = i.readInt(), deep = slots < 0 ? MatterGrid.LEVELS : MatterGrid.SHALLOW; int had = Math.abs(slots); if (had > e.grid.slots) throw new IOException("made with more slots");      // more slots only make the volumes deeper
            e.time = i.readFloat(); i.readInt();
            for (int k = 0; k < 3 * deep; k++) e.low[k] = i.readInt();
            java.util.List<Brick> all = new java.util.ArrayList<>();
            for (int s = 0; s < had; s++) {
                if (!i.readBoolean()) continue;
                Brick b = new Brick(s, i.readInt(), i.readInt(), i.readInt(), i.readInt(), i.readInt()); b.idle = i.readInt(); b.smooth = i.readInt(); all.add(b);
            }
            e.restore(all);
            for (int b : new int[]{e.bricks, e.lists}) { ByteBuffer d = read(i, had * (b == e.bricks ? MatterGrid.WORDS : 1) * 4); if (b == e.bricks) for (Brick k : all) k.grain = d.getInt((k.slot * MatterGrid.WORDS + 11) * 4); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, b); GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, d); }
            for (Part p : parts(e)) { if (i.available() == 0) break; int[] s = size(e, p.texture); if (p.texture != e.page) s[2] = (had + 63) / 64 * (s[2] / ((e.grid.slots + 63) / 64)); ByteBuffer d = read(i, s[0] * s[1] * s[2] * p.bytes); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, p.texture); GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, s[0], s[1], s[2], p.format, p.type, d); }
            for (Brick b : all) { b.walls = true; e.open(b); }
            e.credit = Double.MAX_VALUE;      // as after quiet steps: from nothing a strike in the first step had half its parts
            e.gusts.begin(0, 0, 0, e.time, e.law.windX, e.law.windZ);
            // states of an older lab end here
            try { e.steps = i.readInt(); e.topSpeed = i.readDouble(); int fine = 0; while (fine < 4 && e.grid.levels.get(fine).isEmpty()) fine++; e.crossed = e.topSpeed / Math.max(MatterGrid.ACROSS[fine], 1); e.tight = i.readFloat(); } catch (java.io.EOFException none) { e.steps = 0; }
            double[] t = new double[e.picture.turns().length]; int k = 0; try { while (k < t.length) t[k++] = i.readDouble(); } catch (java.io.EOFException none) { if (k <= 6) java.util.Arrays.fill(t, 0); }        // the detail's phases begin anew: worn lumps may show
            e.picture.turns(t);
            // whose cells give way: without it a strike after the burst had other neighbours in the lab than in the game
            try { if (i.readInt() != GIVERS) throw new java.io.EOFException("kept otherwise"); e.kept(i); } catch (java.io.EOFException older) { Matter.LOG.warn("[matter] this state does not say where its matter came from: which cells give way is not as in the game"); }
        }
        File kept = new File(from + ".grains"); if (!kept.exists()) return; Grains g = e.picture.grains;
        try (DataInputStream i = new DataInputStream(new FileInputStream(kept))) { double[] alive = {i.readDouble(), i.readDouble()}; if (kept.length() != 16 + g.bytes()) return; ByteBuffer d = read(i, g.bytes()); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, g.buffer()); GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, d); g.alive(alive); }
    }
}
