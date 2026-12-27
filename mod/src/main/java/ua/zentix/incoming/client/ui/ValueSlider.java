package ua.zentix.incoming.client.ui;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * Whole-number slider: even or logarithmic scale, on the logarithmic one the drag stops at round values. The wheel and the
 * arrow keys move it by one (with Shift by ten), so any exact value is within reach. The value goes out when the mouse
 * lets go, not at every step of a drag; {@code live} hears the steps.
 */
public class ValueSlider extends AbstractSliderButton {
    private final IntFunction<Component> label;
    private final int min, max;
    private final boolean log;
    private final IntConsumer live, commit;
    private int current, committed;

    public ValueSlider(int w, IntFunction<Component> label, int min, int max, boolean log, int value, IntConsumer live, IntConsumer commit) {
        super(0, 0, w, Ui.H, Component.empty(), 0);
        this.label = label;
        this.min = min;
        this.max = Math.max(min, max);
        this.log = log;
        this.live = live;
        this.commit = commit;
        current = committed = Mth.clamp(value, min, this.max);
        this.value = place(current);
        updateMessage();
    }

    public int current() {
        return current;
    }

    /** Words anew: what they say hangs on more than the value. */
    public void refresh() {
        updateMessage();
    }

    /** Position 0..1 of value {@code v}. */
    private double place(int v) {
        if (max == min) return 0;
        return log ? Math.log((double) v / min) / Math.log((double) max / min) : (double) (v - min) / (max - min);
    }

    private int at(double place) {
        if (!log) return min + (int) Math.round(place * (max - min));
        return Mth.clamp(round(min * Math.pow((double) max / min, place)), min, max);
    }

    /** Nearest of the values people name: 1…10, then by fives to 50, tens to 100, fifties beyond. */
    static int round(double v) {
        int step = v < 10 ? 1 : v < 50 ? 5 : v < 100 ? 10 : 50;
        return (int) Math.round(v / step) * step;
    }

    @Override
    protected void updateMessage() {
        setMessage(label.apply(current));
    }

    @Override
    protected void applyValue() {
        int v = at(value);
        if (v == current) return;
        current = v;
        live.accept(v);
    }

    /** Move by {@code d} exactly, out at once. */
    private void step(int d) {
        int v = Mth.clamp(current + d, min, max);
        if (v == current) return;
        current = v;
        value = place(v);
        updateMessage();
        live.accept(v);
        out();
    }

    private void out() {
        if (current == committed) return;
        committed = current;
        commit.accept(current);
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        super.onRelease(mouseX, mouseY);
        out();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!active || !isMouseOver(mouseX, mouseY) || scrollY == 0) return false;
        step((scrollY > 0 ? 1 : -1) * (Screen.hasShiftDown() ? 10 : 1));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT || key == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT) {
            step((key == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT ? 1 : -1) * (Screen.hasShiftDown() ? 10 : 1));
            return true;
        }
        return false;
    }
}
