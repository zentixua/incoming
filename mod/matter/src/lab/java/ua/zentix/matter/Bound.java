package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GLUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Whether the engine writes only into what is its own ({@code LAB_OPTS=-Dlab.bound=true}, any scene): before every dispatch each storage buffer and image its program declares has to be one of {@link MatterGl}'s, for what another mod left
 * bound there would be written instead, and always the same one of them. Foreign buffers with a pattern stand at every binding a program does not declare and at the ones for commands and copies: at the end they are as they were.
 * The driver's own word on errors, a write past a buffer's end by a copy among them, is told too.
 */
final class Bound {
    private Bound() {}

    private static final int[] SINGLE = {GL40C.GL_DRAW_INDIRECT_BUFFER, GL43C.GL_DISPATCH_INDIRECT_BUFFER, GL31C.GL_COPY_READ_BUFFER, GL31C.GL_COPY_WRITE_BUFFER, GL31C.GL_UNIFORM_BUFFER};
    private static final int[] SINGLES = {GL40C.GL_DRAW_INDIRECT_BUFFER_BINDING, GL43C.GL_DISPATCH_INDIRECT_BUFFER_BINDING, GL31C.GL_COPY_READ_BUFFER, GL31C.GL_COPY_WRITE_BUFFER, GL31C.GL_UNIFORM_BUFFER_BINDING};
    private static final int INDEXED = 16, WORDS = 1024, PATTERN = 0x74726f63;
    private static final Map<Integer, int[][]> ASKS = new HashMap<>();
    private static final Set<String> FAULTS = new TreeSet<>(), RAN = new TreeSet<>();
    private static final List<Integer> FOREIGN = new ArrayList<>();
    /** What a program found at a binding first, which it has to find there always; lists of bricks alone are kept in two places. */
    private static final Map<String, String> ROLES = new HashMap<>(); private static final Set<String> LISTS = Set.of("lists", "spare");
    private static long runs;

    static void watch() {
        GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT); GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS); GLUtil.setupDebugMessageCallback(System.out);
        GL43C.glDebugMessageControl(GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, (java.nio.IntBuffer) null, false); GL43C.glDebugMessageControl(GL11C.GL_DONT_CARE, GL43C.GL_DEBUG_TYPE_ERROR, GL11C.GL_DONT_CARE, (java.nio.IntBuffer) null, true);
        for (int i = 0; i < INDEXED; i++) GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, i, foreign());
        for (int t : SINGLE) GL15C.glBindBuffer(t, foreign());
        MatterGl.runs = Bound::before; Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.printf("bound: %d runs of %d programs, %d faults%s%n", runs, RAN.size(), FAULTS.size(), FAULTS.isEmpty() ? "" : ": " + FAULTS)));
    }

    private static int foreign() {
        int b = GL15C.glGenBuffers(); int[] all = new int[WORDS]; java.util.Arrays.fill(all, PATTERN); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, b); GL15C.glBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, all, GL15C.GL_DYNAMIC_COPY); FOREIGN.add(b); return b;
    }

    /** Bindings of the storage buffers and the units of the images a program declares. */
    private static int[][] asks(int program) {
        int n = GL43C.glGetProgramInterfacei(program, GL43C.GL_SHADER_STORAGE_BLOCK, GL43C.GL_ACTIVE_RESOURCES); int[] at = new int[n], one = new int[1];
        for (int i = 0; i < n; i++) { GL43C.glGetProgramResourceiv(program, GL43C.GL_SHADER_STORAGE_BLOCK, i, new int[]{GL43C.GL_BUFFER_BINDING}, null, one); at[i] = one[0]; }
        List<Integer> units = new ArrayList<>(); int all = GL20C.glGetProgrami(program, GL20C.GL_ACTIVE_UNIFORMS); java.nio.IntBuffer size = org.lwjgl.BufferUtils.createIntBuffer(1), type = org.lwjgl.BufferUtils.createIntBuffer(1);
        for (int i = 0; i < all; i++) {
            String name = GL20C.glGetActiveUniform(program, i, size, type); int t = type.get(0); if (t < GL42C.GL_IMAGE_1D || t > GL42C.GL_UNSIGNED_INT_IMAGE_2D_MULTISAMPLE_ARRAY) continue;
            units.add(GL20C.glGetUniformi(program, GL20C.glGetUniformLocation(program, name)));
        }
        return new int[][]{at, units.stream().mapToInt(i -> i).toArray()};
    }

    private static void before(MatterGl.Program p) {
        runs++; RAN.add(p.key); int[][] of = ASKS.computeIfAbsent(p.id, Bound::asks);
        for (int i : of[0]) { int b = GL30C.glGetIntegeri(GL43C.GL_SHADER_STORAGE_BUFFER_BINDING, i); if (!MatterGl.ours(b, true)) FAULTS.add(p.key + ": storage buffer " + i + " is " + (FOREIGN.contains(b) ? "another's" : b == 0 ? "none" : "unknown"));
            else { String is = MatterGl.WHAT.get(b), was = ROLES.putIfAbsent(p.key + " " + i, is); if (was != null && !was.equals(is) && !(LISTS.contains(was) && LISTS.contains(is))) FAULTS.add(p.key + ": storage buffer " + i + " is " + was + " and " + is); } }
        for (int i : of[1]) { int t = GL30C.glGetIntegeri(GL42C.GL_IMAGE_BINDING_NAME, i); if (t != 0 && !MatterGl.ours(t, false)) FAULTS.add(p.key + ": image " + i + " is another's"); }
        if (runs % 500 == 0) whole();
    }

    /** The foreign buffers hold their pattern, and the bindings the engine has no business with are theirs. */
    static void whole() {
        int was = GL11C.glGetInteger(GL43C.GL_SHADER_STORAGE_BUFFER_BINDING); int[] all = new int[WORDS];
        for (int b : FOREIGN) { GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, b); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, all); for (int v : all) if (v != PATTERN) { FAULTS.add("another's buffer was written"); break; } }
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, was);
        for (int i = GlKeep.BUFFERS; i < INDEXED; i++) if (GL30C.glGetIntegeri(GL43C.GL_SHADER_STORAGE_BUFFER_BINDING, i) != FOREIGN.get(i)) FAULTS.add("storage binding " + i + ", which GlKeep does not keep, was changed");
        for (int i = 0; i < SINGLES.length; i++) if (GL11C.glGetInteger(SINGLES[i]) != FOREIGN.get(INDEXED + i)) FAULTS.add("binding 0x" + Integer.toHexString(SINGLE[i]) + ", which GlKeep does not keep, was changed");
    }
}
