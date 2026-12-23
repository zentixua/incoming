package ua.zentix.together.api;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/**
 * The one list of events that go on, each with a state that says all a player who comes late needs. The probe hands the state to the client of the
 * same game; packets are the library's work.
 */
public final class Running {
    /** A part's event: moves on every tick and tells its state; false: over. */
    public interface Event { boolean tick(); Object state(); Cause cause(); Vec3 at(); }

    private final List<Event> events = new ArrayList<>(); private final List<Consumer<Event>> watchers = new ArrayList<>();

    public void start(Event e) { events.add(e); watchers.forEach(w -> w.accept(e)); }
    /** Who watches from now on hears of what already goes on as well. */
    public void watch(Consumer<Event> w) { watchers.add(w); events.forEach(w); }
    public void tick() { events.removeIf(e -> !e.tick()); }
    public List<Event> events() { return List.copyOf(events); }
}
