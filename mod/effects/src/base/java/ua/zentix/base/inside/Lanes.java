package ua.zentix.base.inside;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorkClock;

/**
 * The one budget of heavy work in a server tick. Each lane has its own {@link WorkClock}; its allowance is bounded by its share and by what the lanes before
 * it left.
 * <p>
 * Early lanes run before the worlds tick, within what the simulation will leave by measure ({@link TickReserve}); after the worlds every lane has its window.
 * Both windows and all worlds spend one allowance. It is a ceiling, there only while vanilla's {@code hasTime} permits: a server behind schedule keeps
 * {@link #BUSY} a lane instead of adding a full budget to an overdue tick. A sprint takes the full cap.
 * <p>
 * Each lane can start one unit, so a slow one never stops it for good; the bound is its deadline plus that unit.
 */
public final class Lanes {
    /** A busy server's allowance for a lane, ns: queues still move. */
    public static final long BUSY = 2_000_000;

    private record Lane(ResourceLocation id, int order, WorkBudget.Share share, WorkBudget.Lane work) {}

    /** Registered at setup, the same for every world. */
    private static final List<Lane> LANES = new CopyOnWriteArrayList<>();
    private static volatile LongSupplier budget = () -> 30_000_000;

    /** Lane time by server tick, indexed like vanilla's tickTimesNanos: a measurement, not the world's state. Every tick overwrites its slot. */
    private static final long[] OWN = new long[100];
    /** The server's whole ticks, the same way: vanilla stops its own watch before {@link ServerTickEvent.Post}, where the lanes work. */
    private static final long[] WHOLE = new long[OWN.length];
    /** Most that is kept free after the lanes for the listeners behind them, ns: one slow tick of theirs must not take the lanes' second. */
    private static final long AFTER_MOST = 5_000_000;

    private static final AtomicInteger NUMBER = new AtomicInteger();
    public static final ExecutorService THREADS = Executors.newFixedThreadPool(Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 1, 2), r -> {
        Thread t = new Thread(r, "Zentix effects " + NUMBER.incrementAndGet());
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    /** A lane in this tick. */
    private static final class Run {
        /** The clock it began with; null: it has not run yet. */
        @Nullable WorkClock clock;
        /** Its window before the worlds was open. */
        boolean early;
        long earlyUsed, earlyBudget;

        long used() {
            return clock == null ? 0 : clock.usedThisTickNanos();
        }
    }

    /** One a server, on the overworld; not saved. */
    private static final class State {
        final TickTiming timing = new TickTiming();
        final Map<ResourceLocation, Run> runs = new HashMap<>();
        /** What the tick still takes once the lanes are done. */
        final TickReserve after = new TickReserve();
        long began, lanesEnded;
        boolean earlyVisited;

        Run run(Lane lane) {
            return runs.computeIfAbsent(lane.id, k -> new Run());
        }

        /** Spent this tick by the others, those behind included: an early window may have come first. */
        long usedBut(Lane lane) {
            long sum = 0;
            for (var e : runs.entrySet()) if (!e.getKey().equals(lane.id)) sum += e.getValue().used();
            return sum;
        }
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    private static final Supplier<AttachmentType<State>> STATE = ATTACHMENTS.register("lanes", () -> AttachmentType.builder(() -> new State()).build());

    private Lanes() {}

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Lanes::begin);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Lanes::beforeWorld);
        // after what other listeners of the tick have put into the queues, before what tells clients of it
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Lanes::afterWorlds);
        // the last of all, so registered after every mod's own: their work after the worlds counts into the reserve
        bus.addListener((FMLCommonSetupEvent s) -> s.enqueueWork(() -> NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Lanes::end)));
    }

    public static synchronized void add(ResourceLocation id, int order, WorkBudget.Share share, WorkBudget.Lane work) {
        if (LANES.stream().anyMatch(l -> l.id.equals(id))) throw new IllegalStateException("lane " + id + " is registered already");
        List<Lane> all = new ArrayList<>(LANES);
        all.add(new Lane(id, order, share, work));
        all.sort(Comparator.comparingInt(Lane::order));
        LANES.clear();
        LANES.addAll(all);
    }

    public static void budget(LongSupplier nanos) {
        budget = nanos;
    }

    public static long budget() {
        return budget.getAsLong();
    }

    public static long ownNanos(int tick) {
        return OWN[Math.floorMod(tick, OWN.length)];
    }

    public static long tickNanos(int tick) {
        return WHOLE[Math.floorMod(tick, WHOLE.length)];
    }

    public static WorkBudget.Spent spent(MinecraftServer server, ResourceLocation lane) {
        Run r = state(server).runs.get(lane);
        return r == null ? new WorkBudget.Spent(0, 0, false) : new WorkBudget.Spent(r.used(), r.earlyUsed, r.early);
    }


    public static TickTiming timing(MinecraftServer server) {
        return state(server).timing;
    }

    private static State state(MinecraftServer server) {
        return server.overworld().getData(STATE);
    }

    /** The worlds, beginning with another one each tick. */
    private static List<ServerLevel> levels(MinecraftServer server) {
        List<ServerLevel> levels = new ArrayList<>();
        server.getAllLevels().forEach(levels::add);
        Collections.rotate(levels, -(server.getTickCount() % levels.size()));
        return levels;
    }

    private static void begin(ServerTickEvent.Pre e) {
        MinecraftServer server = e.getServer();
        State s = state(server);
        s.began = Util.getNanos();
        s.runs.clear();
        s.earlyVisited = false;
        // counting clocks run a scenario the same on any machine: no windows by the wall clock
        if (LANES.stream().anyMatch(l -> l.share.early() && !l.work.clock(server).isCounting())) s.timing.begin(server);
    }

    /** Before the first world, after tickRateManager.tick has applied freeze and step for this tick. */
    private static void beforeWorld(LevelTickEvent.Pre e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        MinecraftServer server = level.getServer();
        State s = state(server);
        if (!s.timing.active) return;
        s.timing.level(level);
        if (s.earlyVisited) return;
        s.earlyVisited = true;
        if (!level.tickRateManager().runsNormally()) return;
        boolean sprint = server.tickRateManager().isSprinting();
        for (Lane lane : LANES) {
            if (!lane.share.early()) continue;
            WorkClock clock = lane.work.clock(server);
            if (clock.isCounting()) continue;
            // others may get work while the worlds tick: leave them their part before they have any
            long cap = TickReserve.cap(budget(), lane.share, s.usedBut(lane), true);
            long allowed = sprint ? cap : e.hasTime() ? s.timing.reserve.earlyNanos(cap, Util.getNanos(), server.getNextTickTime()) : 0;
            if (allowed <= 0) continue; // the unit it may always do stays for the window after the worlds
            Run r = s.run(lane);
            clock.start(allowed, () -> server.tickRateManager().isSprinting() || e.hasTime(), 0);
            r.clock = clock;
            r.early = true;
            r.earlyBudget = allowed;
            lane.work.work(server, levels(server), clock);
            r.earlyUsed = clock.usedThisTickNanos();
        }
    }

    private static void afterWorlds(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        State s = state(server);
        List<ServerLevel> levels = levels(server);
        boolean sprint = server.tickRateManager().isSprinting();
        BooleanSupplier spare = sprint ? () -> true : e::hasTime;
        for (int i = 0; i < LANES.size(); i++) {
            Lane lane = LANES.get(i);
            WorkClock clock = lane.work.clock(server);
            Run r = s.run(lane);
            boolean behind = false;
            for (int j = i + 1; j < LANES.size() && !behind; j++) behind = LANES.get(j).work.pending(server);
            long cap = TickReserve.cap(budget(), lane.share, s.usedBut(lane), behind);
            if (r.early && r.clock == clock) {
                // this is still the same tick: no second decay, budget or counters
                long left = Math.max(0, cap - clock.usedThisTickNanos());
                if (!sprint) left = TickReserve.untilTick(left, Util.getNanos(), server.getNextTickTime());
                // a short early window is no debt: topping it up to BUSY after an autosave would overrun the schedule by several units
                clock.resume(left, spare, 0);
                // if the early work kept to its allowance, the last unit may start what has just come in
                if (r.earlyUsed <= r.earlyBudget && clock.usedThisTickNanos() < cap) clock.allowLateStart();
            } else {
                if (lane.share.early() && !clock.isCounting() && !sprint && spare.getAsBoolean()) cap = TickReserve.untilTick(cap, Util.getNanos(), server.getNextTickTime());
                // a lane that began before the worlds has its cap cut to the tick already
                long left = sprint || lane.share.early() ? Long.MAX_VALUE
                        : server.getNextTickTime() - Math.min(AFTER_MOST, s.after.mandatoryNanos()) - Util.getNanos();
                clock.start(cap, spare, BUSY, left);
                r.clock = clock;
            }
            lane.work.work(server, levels, clock);
            lane.work.after(server, levels);
        }
        long own = 0;
        for (Run r : s.runs.values()) own += r.used();
        OWN[Math.floorMod(server.getTickCount(), OWN.length)] = own;
        s.lanesEnded = Util.getNanos();
    }

    private static void end(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        State s = state(server);
        long now = Util.getNanos();
        WHOLE[Math.floorMod(server.getTickCount(), WHOLE.length)] = now - s.began;
        s.after.observe(now - s.lanesEnded);
        if (s.timing.active) s.timing.finish(server, ownNanos(server.getTickCount()));
    }
}
