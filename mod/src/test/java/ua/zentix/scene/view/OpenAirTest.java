package ua.zentix.scene.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Outside air window at the eye ({@link OpenAir}): by section, the eye is far from the edge at any location in the section. */
class OpenAirTest {
    /** The window size in the shader ({@code pall.glsl}: {@code PALL_OPEN_SIZE}) is the same as the texture. */
    @Test
    void shaderKnowsTheWindowSize() throws java.io.IOException {
        try (var in = OpenAirTest.class.getResourceAsStream("/assets/incoming/shaders/include/pall.glsl")) {
            String glsl = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(glsl.contains(String.format(java.util.Locale.ROOT, "const vec3 PALL_OPEN_SIZE = vec3(%d.0, %d.0, %d.0);",
                    OpenAir.SIZE_XZ, OpenAir.SIZE_Y, OpenAir.SIZE_XZ)), "PALL_OPEN_SIZE ≠ OpenAir.SIZE_*");
        }
    }

    @Test
    void eyeStaysFarFromTheWindowEdge() {
        for (int size : new int[]{OpenAir.SIZE_XZ, OpenAir.SIZE_Y}) {
            for (int eye = -100; eye <= 100; eye++) {
                int start = OpenAir.start(eye, size);
                assertEquals(0, Math.floorMod(start, 16), "window - in sections");
                assertTrue(eye - start >= size / 2 - 8 && start + size - 1 - eye >= size / 2 - 8,
                        "eye " + eye + " in the window " + start + "…" + (start + size - 1));
            }
        }
    }

    /**
     * A fresh window (first pall frame of a detonation, a teleport) reads at most {@link OpenAir#FILL} sections a frame,
     * nearest the eye first, and is whole within ⌈SECTIONS / FILL⌉ frames; a whole window keeps its rotation of
     * {@link OpenAir#REFRESH} sections a frame, each section reread in turn. All 216 in one frame cost 349 ms.
     */
    @Test
    void freshWindowFillsNearestFirstWithinTheBudget() {
        long[] stored = new long[OpenAir.SECTIONS], keys = new long[OpenAir.SECTIONS];
        java.util.Arrays.fill(stored, Long.MIN_VALUE);
        int ex = 120, ey = 4, ez = -37;
        int sx0 = OpenAir.start(ex * 16, OpenAir.SIZE_XZ) >> 4, sy0 = OpenAir.start(ey * 16, OpenAir.SIZE_Y) >> 4,
                sz0 = OpenAir.start(ez * 16, OpenAir.SIZE_XZ) >> 4;
        int i = 0;
        for (int sx = sx0; sx < sx0 + OpenAir.SIZE_XZ / 16; sx++)
            for (int sy = sy0; sy < sy0 + OpenAir.SIZE_Y / 16; sy++)
                for (int sz = sz0; sz < sz0 + OpenAir.SIZE_XZ / 16; sz++) keys[i++] = net.minecraft.core.SectionPos.asLong(sx, sy, sz);
        int[] due = new int[OpenAir.FILL];
        int frames = 0, lastDistance = -1;
        while (true) {
            int n = OpenAir.plan(keys, stored, ex, ey, ez, 0, due);
            assertTrue(n <= OpenAir.FILL);
            boolean fresh = false;
            for (int k = 0; k < n; k++) {
                long key = keys[due[k]];
                int slot = OpenAir.slot(net.minecraft.core.SectionPos.x(key), net.minecraft.core.SectionPos.y(key), net.minecraft.core.SectionPos.z(key));
                if (stored[slot] == key) continue;
                fresh = true;
                int dx = net.minecraft.core.SectionPos.x(key) - ex, dy = net.minecraft.core.SectionPos.y(key) - ey, dz = net.minecraft.core.SectionPos.z(key) - ez;
                int d = dx * dx + dy * dy + dz * dz;
                assertTrue(d >= lastDistance, "nearest first");
                lastDistance = d;
                stored[slot] = key;
            }
            if (!fresh) break;
            frames++;
        }
        assertEquals((OpenAir.SECTIONS + OpenAir.FILL - 1) / OpenAir.FILL, frames, "a whole window in ⌈SECTIONS / FILL⌉ frames");
        for (long key : keys)
            assertEquals(key, stored[OpenAir.slot(net.minecraft.core.SectionPos.x(key), net.minecraft.core.SectionPos.y(key), net.minecraft.core.SectionPos.z(key))]);
        // whole window: only the rotation, from where it stands
        int n = OpenAir.plan(keys, stored, ex, ey, ez, 210, due);
        assertEquals(OpenAir.REFRESH, n);
        for (int k = 0; k < n; k++) assertEquals((210 + k) % OpenAir.SECTIONS, due[k]);
    }

    /**
     * A section whose light layer the client's engine replaced (a wall broken, a crater dug: copy-on-write gives the section a
     * new layer) is due at once, nearest first with the missing ones, not after a whole rotation of
     * {@link OpenAir#SECTIONS} / {@link OpenAir#REFRESH} frames: until it is reread, dust stays out of the old walls.
     */
    @Test
    void aChangedSectionIsRereadAtOnce() {
        long key = net.minecraft.core.SectionPos.asLong(3, 4, 5);
        Object sky = new Object(), lamps = new Object();
        assertEquals(key, OpenAir.changed(key, sky, sky, lamps, lamps), "unchanged layers keep the slot");
        assertEquals(~key, OpenAir.changed(key, sky, new Object(), lamps, lamps), "new skylight");
        assertEquals(~key, OpenAir.changed(key, sky, sky, lamps, new Object()), "new block light");
        assertEquals(~key, OpenAir.changed(key, sky, null, lamps, lamps), "skylight gone");
        // a whole window with one section changed far from the eye: planned in the next frame, before any rotation
        long[] stored = new long[OpenAir.SECTIONS], keys = new long[OpenAir.SECTIONS];
        int ex = 120, ey = 4, ez = -37, i = 0;
        int sx0 = OpenAir.start(ex * 16, OpenAir.SIZE_XZ) >> 4, sy0 = OpenAir.start(ey * 16, OpenAir.SIZE_Y) >> 4,
                sz0 = OpenAir.start(ez * 16, OpenAir.SIZE_XZ) >> 4;
        for (int sx = sx0; sx < sx0 + OpenAir.SIZE_XZ / 16; sx++)
            for (int sy = sy0; sy < sy0 + OpenAir.SIZE_Y / 16; sy++)
                for (int sz = sz0; sz < sz0 + OpenAir.SIZE_XZ / 16; sz++) keys[i++] = net.minecraft.core.SectionPos.asLong(sx, sy, sz);
        for (long k : keys)
            stored[OpenAir.slot(net.minecraft.core.SectionPos.x(k), net.minecraft.core.SectionPos.y(k), net.minecraft.core.SectionPos.z(k))] = k;
        int far = OpenAir.SECTIONS - 1;
        long k = keys[far];
        int slot = OpenAir.slot(net.minecraft.core.SectionPos.x(k), net.minecraft.core.SectionPos.y(k), net.minecraft.core.SectionPos.z(k));
        stored[slot] = OpenAir.changed(k, sky, new Object(), lamps, lamps);
        int[] due = new int[OpenAir.FILL];
        int n = OpenAir.plan(keys, stored, ex, ey, ez, 0, due);
        boolean planned = false;
        for (int d = 0; d < n; d++) planned |= due[d] == far;
        assertTrue(planned, "the changed section is due in the next frame");
    }

    @Test
    void anEngineThatCopiesEveryLayerFallsBackToTheRotation() {
        // a vanilla frame renews only what changed; a window renewed whole three frames in a row is an engine copying on read
        assertTrue(!OpenAir.engineCopies(2));
        assertTrue(OpenAir.engineCopies(3));
    }

    /** Only a window with nothing of its own is wiped at once: one section held or awaited keeps the rest as they are. */
    @Test
    void aWindowIsWipedOnlyWhenNothingOfItIsHeld() {
        long[] stored = new long[OpenAir.SECTIONS], keys = new long[OpenAir.SECTIONS];
        java.util.Arrays.fill(stored, Long.MIN_VALUE);
        int i = 0;
        for (int sx = 0; sx < OpenAir.SIZE_XZ / 16; sx++)
            for (int sy = 0; sy < OpenAir.SIZE_Y / 16; sy++)
                for (int sz = 0; sz < OpenAir.SIZE_XZ / 16; sz++) keys[i++] = net.minecraft.core.SectionPos.asLong(sx, sy, sz);
        assertTrue(OpenAir.nothingHeld(keys, stored));
        int slot = OpenAir.slot(net.minecraft.core.SectionPos.x(keys[70]), net.minecraft.core.SectionPos.y(keys[70]), net.minecraft.core.SectionPos.z(keys[70]));
        for (long have : new long[]{keys[70], ~keys[70]}) {
            stored[slot] = have;
            assertFalse(OpenAir.nothingHeld(keys, stored));
        }
    }

    /** Two passes of one picture share the window; the next picture of a camera that stands still reads what changed. */
    @Test
    void aStillCamerasWindowIsKeptUp() {
        assertTrue(OpenAir.kept(7, 7, true));
        assertFalse(OpenAir.kept(7, 8, true), "the next picture");
        assertFalse(OpenAir.kept(7, 7, false), "another eye or world");
        assertFalse(OpenAir.kept(-1, 0, true), "a view not brought yet");
    }

    @Test
    void cellsOfALightLayerAreReadAsTheGameReadsThem() {
        var layer = new net.minecraft.world.level.chunk.DataLayer();
        var random = new java.util.Random(3);
        for (int i = 0; i < 4096; i++) layer.set(i & 15, i >> 8, i >> 4 & 15, random.nextInt(16));
        byte[] bytes = layer.getData();
        for (int i = 0; i < 4096; i++) assertEquals(layer.get(i & 15, i >> 8, i >> 4 & 15), OpenAir.nibble(bytes, i));
    }

    /** A flash asks for the window first: what lies wholly under the land is no open air while it waits to be read, or the ball lights the rock of a mine. */
    @Test
    void whatLiesUnderTheLandWaitsShut() {
        assertTrue(OpenAir.under(64, 2), "blocks 32 to 47 under a surface at 64");
        assertTrue(OpenAir.under(64, 3), "48 to 63");
        assertFalse(OpenAir.under(63, 3), "the surface lies in it");
        assertFalse(OpenAir.under(64, 4), "the sky begins in it");
        assertTrue(OpenAir.under(-17, -3), "under a low land");
    }

    /** A flash lit a wall about to break blue-black for a frame: the rubble's cells before it held no light yet or any more. */
    @Test
    void rubbleKeepsTheLightTheAirHadAndOpenGroundWaitsForNone() {
        assertEquals(255, OpenAir.late(true, 0), "nothing over it: open before the engine says so");
        assertEquals(238, OpenAir.late(false, 238), "just buried: as the wall behind it is still drawn");
        assertEquals(254, OpenAir.late(false, 255), "told from open ground");
        assertEquals(0, OpenAir.late(false, 0), "rock, and a room that was dark");
    }

    /** A cell buried keeps its light for a moment, however often its section is read, and no longer: a room roofed over was lit by the next flash for good. */
    @Test
    void whatABuriedCellKeepsEnds() {
        long began = 5_000_000_000L;
        int light = 255, stood = 0;
        for (long at = 0; at < 3 * OpenAir.KEEPS; at += OpenAir.KEEPS / 10) {
            // read again ten times a second: the engine has said 0 since the first time
            stood = OpenAir.late(false, OpenAir.had(light, stood, OpenAir.keeps(began, began + at)));
            light = 0;
            assertEquals(at < OpenAir.KEEPS ? 254 : 0, stood, "after " + at / 1e9 + " s");
        }
        assertFalse(OpenAir.keeps(0, 1), "nothing was buried");
    }
}
