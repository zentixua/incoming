package ua.zentix.base.inside;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import jdk.jfr.Category;
import jdk.jfr.DataAmount;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;
import jdk.jfr.Timespan;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Trace;

/**
 * Every server tick in a Java recording: when it was, how long, how much of it the processor worked, what it allocated. Beside the recording's own samples of the
 * server thread this tells what each system costs a tick, in anybody's game: {@code tools/server_bench.py cost <file.jfr>}. With nobody recording nothing is made.
 */
public final class TickTrace {
    private static @Nullable Ticked now;

    private TickTrace() {}

    public static void register(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, TickTrace::begin);
        // the last of all, as Lanes::end
        bus.addListener((FMLCommonSetupEvent s) -> s.enqueueWork(() -> NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, TickTrace::end)));
    }

    private static void begin(ServerTickEvent.Pre e) {
        now = null;
        if (!Trace.on()) return;
        Ticked t = new Ticked();
        // a Java without these counters still has the tick itself
        if (ManagementFactory.getThreadMXBean() instanceof ThreadMXBean m) {
            t.cpu = m.getCurrentThreadCpuTime();
            t.allocated = m.getCurrentThreadAllocatedBytes();
        }
        now = t;
        t.begin();
    }

    private static void end(ServerTickEvent.Post e) {
        Ticked t = now;
        if (t == null) return;
        now = null;
        t.end();
        if (ManagementFactory.getThreadMXBean() instanceof ThreadMXBean m) {
            t.cpu = m.getCurrentThreadCpuTime() - t.cpu;
            t.allocated = m.getCurrentThreadAllocatedBytes() - t.allocated;
        }
        t.players = e.getServer().getPlayerCount();
        t.commit();
    }

    @Name("zentix.Tick")
    @Label("Server tick")
    @Category("Zentix")
    @StackTrace(false)
    private static final class Ticked extends Event {
        @Label("Processor time") @Timespan(Timespan.NANOSECONDS) long cpu;
        @Label("Allocated") @DataAmount long allocated;
        @Label("Players") int players;
    }
}
