package ua.zentix.incoming.client.fx.layer;

import net.minecraft.client.renderer.ShaderInstance;

import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;

/**
 * The two programs of the layer's quads: {@code tubes} draws any of them, {@code plain} all but smoke tubes ({@link FxQuads#tube}). A card keeps as many registers for every
 * pixel of a program as its dearest branch takes: 117 with the tubes in it, 48 without, and the more a pixel keeps, the fewer are worked on at once.
 */
record LayerPrograms(ShaderInstance tubes, ShaderInstance plain) {
    void each(Consumer<ShaderInstance> to) {
        to.accept(plain);
        if (tubes != plain) to.accept(tubes);
    }

    ShaderInstance of(boolean tubes) { return tubes ? this.tubes : plain; }

    /** Sorted places from..to, {@code tubes}: there are smoke tubes among them. */
    interface Run { void draw(boolean tubes, int from, int to); }

    /**
     * Sorted places from..to in order, cut into runs: a stretch without a {@code tube} that covers at least {@code worth} (by {@code area}) goes by itself, a smaller one with
     * the tubes round it, for another program costs the processor too.
     */
    static void runs(int from, int to, IntPredicate tube, IntUnaryOperator area, int worth, Run run) {
        int start = from, clear = from;
        long covered = 0;
        for (int k = from; k <= to; k++) {
            if (k < to && !tube.test(k)) {
                covered += area.applyAsInt(k);
                continue;
            }
            if (k > clear && covered >= worth) {
                if (clear > start) run.draw(true, start, clear);
                run.draw(false, clear, k);
                start = k;
            }
            if (k == to) break;
            clear = k + 1;
            covered = 0;
        }
        if (start < to) run.draw(clear > start, start, to);
    }
}
