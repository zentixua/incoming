package ua.zentix.incoming.scenario;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.aim.Designator;
import ua.zentix.incoming.client.hud.RadarScope;
import ua.zentix.incoming.client.hud.StrikesHud;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.function.Consumer;

/**
 * What the interface costs a frame: {@code ui on cost}. The open screen, else the flights, the radar and the binoculars, is drawn {@link #TIMES} times over within one frame; the log then has a line {@code UICOST}: the render
 * thread's median time, batches sent out of the shared buffer (each a draw call; sprites and tiles are not in it) and bytes allocated, for one.
 */
final class UiCost {
    private static final int TIMES = 200;
    private static boolean asked;

    static {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) -> run("screen", g -> e.getScreen().render(g, e.getMouseX(), e.getMouseY(), e.getPartialTick())));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderGuiEvent.Post e) -> {
            if (Minecraft.getInstance().screen != null) return;
            run("hud", g -> {
                StrikesHud.render(g, e.getPartialTick());
                RadarScope.render(g, e.getPartialTick());
                Designator.renderHud(g, e.getPartialTick());
            });
        });
    }

    private UiCost() {}

    static void ask() {
        asked = true;
    }

    private static final class Counted extends MultiBufferSource.BufferSource {
        int batches;

        Counted(ByteBufferBuilder to) {
            super(to, new Object2ObjectLinkedOpenHashMap<>());
        }

        @Override
        public void endBatch(RenderType type) {
            if (startedBuilders.containsKey(type)) batches++;
            super.endBatch(type);
        }
    }

    private static void run(String what, Consumer<GuiGraphics> draw) {
        if (!asked) return;
        asked = false;
        try (ByteBufferBuilder to = new ByteBufferBuilder(786432)) {
            measure(what, draw, new Counted(to));
        }
    }

    private static void measure(String what, Consumer<GuiGraphics> draw, Counted source) {
        GuiGraphics g = new GuiGraphics(Minecraft.getInstance(), source);
        for (int i = 0; i < TIMES; i++) draw.accept(g);
        source.batches = 0;
        long[] took = new long[TIMES];
        var thread = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long bytes = thread.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < TIMES; i++) {
            long start = System.nanoTime();
            draw.accept(g);
            g.flush();
            took[i] = System.nanoTime() - start;
        }
        bytes = thread.getCurrentThreadAllocatedBytes() - bytes;
        Arrays.sort(took);
        Incoming.LOG.info("UICOST {}: {} ms, batches {}, allocated {} KB", what, String.format(java.util.Locale.ROOT, "%.3f", took[TIMES / 2] / 1e6), source.batches / TIMES, bytes / TIMES / 1024);
    }
}
