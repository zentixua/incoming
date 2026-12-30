package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The render thread never waits for the card in the matter pass: calls that may leave the driver to wait for queued frames stay out of it. */
class MatterWaitsTest {
    private static final Path ENGINE = Path.of("matter/src/main/java/ua/zentix/matter"), CODE = Path.of("src/main/java/ua/zentix/incoming/client"),
            SCENE = Path.of("effects/src/scene/java/ua/zentix");
    private static final Pattern WAITS = Pattern.compile("\\bgl(GetBufferSubData|BufferSubData|TexSubImage[23]D|TexImage[23]D|GetTexImage|GetTextureImage|ReadPixels|Finish|MapBuffer|MapBufferRange|UnmapBuffer|ClientWaitSync|GetQueryObject\\w*)\\(");

    /** Where such calls are and why they do not wait, or never run in the game. */
    private static final Map<String, Integer> KNOWN = Map.of(
            "MatterStream", 8,      // the mapped memory itself: fences asked with no time to wait, but for checks
            "MatterCost", 5,        // stamps, taken once the driver says they are there; whether they are, for the log of calls
            "Load", 1,              // a frame of many steps, which nobody sees or which shows none of them: no longer than its own bound
            "Costs", 3,             // stamps of the works of a step, taken once the driver says they are there
            "MatterGl", 2,          // a new texture without glClearTexImage; the lab's watch
            "MatterEngine", 1,      // held(): checks
            "MatterPicture", 2,     // counted(): the lab
            "Matter", 1);       // exact mode

    @Test
    void nothingInThePassWaitsForTheCard() throws IOException {
        Map<String, Integer> found = new java.util.TreeMap<>();
        try (var files = Files.list(ENGINE)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) { int n = count(p); if (n > 0) found.put(p.getFileName().toString().replace(".java", ""), n); }
        }
        assertEquals(new java.util.TreeMap<>(KNOWN), found, "a new call that may wait for queued frames: uploads and readings go through MatterStream");
        for (String f : new String[]{"scene/view/OpenAir", "scene/view/MovingLight", "matter/MatterPass", "matter/OurSurroundings"}) {
            // the window's texture is made once
            assertEquals(f.endsWith("OpenAir") ? 1 : 0, count((f.startsWith("scene/") ? SCENE : CODE).resolve(f + ".java")), f + ": the window's voxels go through MatterStream");
        }
    }

    /** Storage that may be given anew the driver may move and copy as it likes: only where the driver has no fixed one ({@code MatterGl.buffer}, {@code MatterStream}). */
    @Test
    void storageOnTheCardIsFixed() throws IOException {
        Map<String, Integer> found = new java.util.TreeMap<>();
        try (var files = Files.list(ENGINE)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) { int n = Files.readString(p).split("glBufferData\\(", -1).length - 1; if (n > 0) found.put(p.getFileName().toString().replace(".java", ""), n); }
        }
        assertEquals(Map.of("MatterGl", 1, "MatterStream", 1), found);
    }

    private static int count(Path p) throws IOException {
        int n = 0; Matcher m = WAITS.matcher(Files.readString(p)); while (m.find()) n++; return n;
    }
}
