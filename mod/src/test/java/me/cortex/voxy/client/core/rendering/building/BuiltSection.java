package me.cortex.voxy.client.core.rendering.building;

import me.cortex.voxy.common.util.MemoryBuffer;

/** Voxy's class as {@code VoxyHold} knows it. */
public class BuiltSection {
    public final long position;
    public final MemoryBuffer geometryBuffer = new MemoryBuffer(100);
    public final String name;
    public int freed;

    public BuiltSection(long position, String name) {
        this.position = position;
        this.name = name;
    }

    public void free() {
        freed++;
    }
}
