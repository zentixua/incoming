package ua.zentix.world;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;

/** {@code LAB_SPIKES=<ms>}: each tick that took longer is told in the log with what of it went to the engine, by kind ({@link LevelLaws.Took}), and to the collector. */
@Mod(Base.ID)
public final class Spikes {
    private static final int OVER = Integer.getInteger("lab.spikes", 0);

    private long began, collected;
    private long[] took = new long[LevelLaws.Took.values().length];

    public Spikes() {
        if (OVER == 0) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> {
            began = System.nanoTime();
            took = took(e.getServer().overworld());
            collected = collected();
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> {
            double ms = (System.nanoTime() - began) / 1e6;
            if (ms < OVER) return;
            long[] now = took(e.getServer().overworld());
            StringBuilder s = new StringBuilder();
            for (LevelLaws.Took t : LevelLaws.Took.values()) s.append(' ').append(t.name().toLowerCase(java.util.Locale.ROOT)).append(' ').append((now[t.ordinal()] - took[t.ordinal()]) / 100_000 / 10.);
            Base.LOG.info("SPIKE tick {}: {} ms, of it the collector {}, the engine{}", e.getServer().getTickCount(), Math.round(ms), collected() - collected, s);
        });
    }

    private static long[] took(ServerLevel level) {
        LevelLaws l = WorldLaws.of(level);
        return l == null ? new long[LevelLaws.Took.values().length] : Arrays.copyOf(l.took, l.took.length);
    }

    private static long collected() {
        long ms = 0;
        for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) ms += b.getCollectionTime();
        return ms;
    }
}
