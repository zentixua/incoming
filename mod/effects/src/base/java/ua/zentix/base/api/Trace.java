package ua.zentix.base.api;

import java.util.Locale;
import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.EventType;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;

/**
 * Turning points only our mods know, written into the Java recording (JFR) that somebody makes of the game: with nobody recording nothing is made, kept or sent.
 * {@code jfr print --categories Zentix file.jfr} tells them with their time and thread. Any thread. Ask {@link #on} before anything is worked out for one:
 * {@code if (Trace.on()) Trace.write("wave.came", at, kpa, metres, "kPa, m");}
 */
public final class Trace {
    private static final @Nullable EventType TYPE = type();

    private Trace() {}

    /** A Java without its recorder has no such events, and nothing else changes. */
    private static @Nullable EventType type() {
        try {
            return EventType.getEventType(Told.class);
        } catch (LinkageError | InternalError | RuntimeException e) {
            Base.LOG.info("No events for a Java recording: {}", e.toString());
            return null;
        }
    }

    /** Whether somebody records them now. */
    public static boolean on() {
        return TYPE != null && TYPE.isEnabled();
    }

    /**
     * @param what what happened, {@code area.event}
     * @param at   where; null: nowhere
     * @param a    its first number, {@code b} the second; the text begins with what they are
     * @param text as {@link String#format}
     */
    public static void write(String what, @Nullable Vec3 at, double a, double b, String text, Object... of) {
        if (!on()) return;
        Told t = new Told();
        t.what = what;
        t.x = at == null ? Double.NaN : at.x;
        t.y = at == null ? Double.NaN : at.y;
        t.z = at == null ? Double.NaN : at.z;
        t.a = a;
        t.b = b;
        t.text = of.length == 0 ? text : words(text, of);
        t.commit();
    }

    /** A recording never disturbs what it records: a text that fails is told as it stands. */
    private static String words(String text, Object... of) {
        try {
            return String.format(Locale.ROOT, text, of);
        } catch (RuntimeException e) {
            return text + " (" + e + ")";
        }
    }

    @Name("zentix.Event")
    @Label("Zentix event")
    @Category("Zentix")
    @Description("A turning point in one of the Zentix mods")
    @StackTrace(false)
    private static final class Told extends Event {
        @Label("What") String what;
        @Label("X") double x;
        @Label("Y") double y;
        @Label("Z") double z;
        @Label("First number") double a;
        @Label("Second number") double b;
        @Label("Text") String text;
    }
}
