package ua.zentix.scene.view;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;

/**
 * A core program of ours. Another mod may put a new program in its place at any time: Veil, which Sable carries, builds every core program anew after the resources are loaded and again when a world comes,
 * and changes it inside {@link #apply}, or at a frame's end. Two things follow, and both are settled here for all programs.
 * <ul>
 * <li>What was written into the program before {@code apply} is lost. The game itself gives units only to the flat textures it knows; a {@code sampler3D} left on unit 0 beside a flat one makes the card refuse the
 * draw ({@code GL_INVALID_OPERATION}). So a program is told its units once, when it is made, and writes them after the change ({@link #apply}); who draws only binds the textures.</li>
 * <li>A driver finishes a program at its first draw: one drawn in the warm-up and then replaced is new again. The warm-up keeps which program each of its passes drew with ({@link #watch}) and runs a pass again when one is another now.</li>
 * </ul>
 */
public final class OwnShader extends ShaderInstance {
    /** Those there are now. Render thread. */
    private static final List<OwnShader> ALL = new ArrayList<>();
    /** Who draws is noted here, while a pass of the warm-up runs. */
    private static @Nullable Map<OwnShader, Integer> watch;
    /** The warm-up is over: a program that draws for the first time now makes the player wait. */
    public static boolean warmed;
    /** For so long none of them has changed: Veil changes one a frame, and a pass has several, ns. */
    private static final long REST = 1_000_000_000L;
    private static long changed;

    private final Map<String, Integer> units;
    /** Pairs of a sampler's place in the program now known and its unit; null: not asked yet. The driver looks a name up each time it is asked, and may first have to end what it was given before. */
    private int @Nullable [] places;
    /** The program last seen here, and whether it has drawn. */
    private int known;
    private boolean drew;
    /** When a first draw after the warm-up began; 0: none is going on. */
    private long late;

    /** @param units texture units of the samplers the game does not bind; those this program has not are passed over */
    public OwnShader(ResourceProvider from, ResourceLocation id, VertexFormat format, Map<String, Integer> units) throws IOException {
        super(from, id, format);
        this.units = units; known = getId(); ALL.add(this);
    }

    @Override
    public void apply() {
        super.apply();
        look();
        int program = getId();
        if (places == null) places = places(program, units);
        for (int i = 0; i < places.length; i += 2) Uniform.uploadInteger(places[i], places[i + 1]);
        if (watch != null) watch.put(this, program);
        else if (!drew && warmed) late = System.nanoTime();
        drew = true;
    }

    private static int[] places(int program, Map<String, Integer> units) {
        var found = new IntArrayList();
        units.forEach((name, unit) -> {
            int at = Uniform.glGetUniformLocation(program, name);
            if (at >= 0) {
                found.add(at);
                found.add((int) unit);
            }
        });
        return found.toIntArray();
    }

    /** The draw is behind us: what the player waited for a program the warm-up did not have is told once. */
    @Override
    public void clear() {
        if (late != 0) Base.LOG.info(String.format(Locale.ROOT, "Program %s draws for the first time after the warm-up: %.1f ms", getName(), (System.nanoTime() - late) / 1e6));
        late = 0;
        super.clear();
    }

    @Override
    public void close() {
        ALL.remove(this);
        super.close();
    }

    private void look() {
        if (getId() == known) return;
        known = getId(); places = null; drew = false; changed = System.nanoTime();
    }

    /** Whoever draws from here on is put into {@code to} with the program it drew with; null: nobody asks. */
    public static void watch(@Nullable Map<OwnShader, Integer> to) { watch = to; }

    /** Looks at every program, once a frame; whether all have been the same for a while. */
    public static boolean settled() {
        for (OwnShader s : ALL) s.look();
        return System.nanoTime() - changed > REST;
    }
}
