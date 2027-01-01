package ua.zentix.scene.light;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Light of a great change worked out by the client's own light engine on another thread, as a server does it: whoever asks for light meanwhile gets the old one, for the engine shows its work only when
 * it is done. A tower that goes takes the engine 200 ms, which was a frame. What others want of the engine in that time waits its turn ({@code LevelLightEngineMixin}). Render thread.
 */
public final class LightAside {
    /** So many changed blocks the engine does within the frame, 3 ms. */
    public static final int FEW = 2000;
    private static final Logger LOG = LogUtils.getLogger();

    /** The game's engine, by our mixin; where another mod has put its own in its place, or the mixin is not there, light is worked out within the frame as ever. */
    public interface Engine {
        void zentix$aside(@Nullable LightAside now);

        /** It is the game's own. */
        boolean zentix$own();
    }

    private record Great(LongArrayList cells, Consumer<LongSet> lit) {}

    /** The one at work; null: none. */
    @Nullable
    private static volatile LightAside now;
    private static final LongSet NONE = LongSet.of();
    /** In {@link #later}: the engine is to do what it has. */
    private static final Object RUN = new Object();

    private final LevelLightEngine engine;
    /** The same. */
    private final Engine gate;
    /** What the others asked for since it began, in order: a {@link Runnable}, a {@link Great}, {@link #RUN}, or places to look at ({@link LongArrayList}). */
    private final ArrayDeque<Object> later = new ArrayDeque<>();
    /** Sections whose light is another now. */
    private final LongOpenHashSet marks = new LongOpenHashSet();
    private final Consumer<LongSet> lit;
    private final Executor on;
    private final CompletableFuture<Void> work;
    @Nullable
    private volatile Thread worker;

    LightAside(LevelLightEngine engine, Engine gate, LongArrayList cells, Consumer<LongSet> lit, Executor on) {
        this.engine = engine;
        this.gate = gate;
        this.lit = lit;
        this.on = on;
        now = this;
        gate.zentix$aside(this);
        work = CompletableFuture.runAsync(() -> run(cells), on);
    }

    /**
     * The light at these places is another, for their blocks are.
     *
     * @param lit told once the new light is there, in this call or in a later frame: sections to draw anew for it that the game was not told of
     */
    public static void changed(ClientLevel level, LongArrayList cells, Consumer<LongSet> lit) {
        changed(level.getChunkSource().getLightEngine(), cells, lit, Util.backgroundExecutor());
    }

    static void changed(LevelLightEngine engine, LongArrayList cells, Consumer<LongSet> lit, Executor on) {
        LightAside busy = now;
        if (busy != null && busy.engine == engine) busy.later.add(new Great(cells, lit));
        else if (cells.size() > FEW && busy == null && engine instanceof Engine e && e.zentix$own()) new LightAside(engine, e, cells, lit, on);
        else {
            look(engine, cells);
            lit.accept(NONE);
        }
    }

    private static void look(LevelLightEngine engine, LongArrayList cells) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < cells.size(); i++) engine.checkBlock(at.set(cells.getLong(i)));
    }

    private void run(LongArrayList cells) {
        worker = Thread.currentThread();
        try {
            look(engine, cells);
            engine.runLightUpdates();
        } catch (RuntimeException e) {
            LOG.warn("Light of {} changed blocks is not worked out to its end", cells.size(), e);
        } finally {
            worker = null;
        }
    }

    // ---- what the others want of the engine ----

    private boolean own() {
        return worker == Thread.currentThread();
    }

    /** Whether this waits for the work; else the engine does it at once. */
    public boolean waits(Runnable what) {
        if (own()) return false;
        later.add(what);
        return true;
    }

    public boolean waits(BlockPos at) {
        if (own()) return false;
        if (later.peekLast() instanceof LongArrayList cells) cells.add(at.asLong());
        else later.add(LongArrayList.of(at.asLong()));
        return true;
    }

    /** The same for a run of the engine: one for all frames that asked. */
    public boolean waits() {
        if (own()) return false;
        if (later.peekLast() != RUN) later.add(RUN);
        return true;
    }

    /** A section's light has changed: whether that was the work here, whose sections are told of when it is done. */
    public static boolean takes(long section) {
        LightAside a = now;
        if (a == null || !a.own()) return false;
        a.marks.add(section);
        return true;
    }

    // ---- the end ----

    /** Once a frame: what is done is taken in, and what waited goes on. */
    public static void frame() {
        LightAside a = now;
        if (a != null && a.work.isDone()) a.ends();
    }

    /** For a film and the tests: does not go on before the light is there. */
    public static void finish() {
        for (LightAside a; (a = now) != null; a.ends()) a.work.join();
    }

    private void ends() {
        gate.zentix$aside(null);
        now = null;
        try {
            lit.accept(marks);
        } finally {
            while (!later.isEmpty()) {
                // another great one among them: what came after it waits for that
                LightAside next = now;
                if (next != null) {
                    next.later.addAll(later);
                    return;
                }
                Object what = later.poll();
                if (what == RUN) engine.runLightUpdates();
                else switch (what) {
                    case Runnable r -> r.run();
                    case Great g -> changed(engine, g.cells, g.lit, on);
                    case LongArrayList cells -> changed(engine, cells, LightAside::draw, on);
                    default -> throw new IllegalStateException();
                }
            }
        }
    }

    private static void draw(LongSet sections) {
        var mc = Minecraft.getInstance();
        if (!sections.isEmpty() && mc.level != null) for (long s : sections) mc.levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
    }
}
