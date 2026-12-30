package ua.zentix.base.inside;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.function.LongSupplier;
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
import ua.zentix.base.Base;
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
        t.cpu = Counters.cpu.getAsLong();
        t.allocated = Counters.allocated.getAsLong();
        now = t;
        t.begin();
    }

    private static void end(ServerTickEvent.Post e) {
        Ticked t = now;
        if (t == null) return;
        now = null;
        t.end();
        t.cpu = Counters.cpu.getAsLong() - t.cpu;
        t.allocated = Counters.allocated.getAsLong() - t.allocated;
        t.players = e.getServer().getPlayerCount();
        t.commit();
    }

    /** Of the thread that asks. A Java without them still has the tick itself, with zeros. */
    private static final class Counters {
        static LongSupplier cpu = () -> 0, allocated = () -> 0;

        static {
            try {
                if (ManagementFactory.getThreadMXBean() instanceof ThreadMXBean m) {
                    m.getCurrentThreadCpuTime();
                    m.getCurrentThreadAllocatedBytes();
                    cpu = m::getCurrentThreadCpuTime;
                    allocated = m::getCurrentThreadAllocatedBytes;
                }
            } catch (LinkageError | RuntimeException e) {
                Base.LOG.info("No thread counters for a Java recording: {}", e.toString());
            }
        }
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
