package ua.zentix.world;

import java.io.UncheckedIOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Became;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorkClock;
import ua.zentix.destruction.law.Doors;
import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Laws;
import ua.zentix.laws.run.Answers;
import ua.zentix.laws.run.Run;

/** The engine of consequences in the worlds of a server: where it is given something, and where the game's events reach it. */
@Mod(Base.ID)
public final class WorldLaws {
    /** The one switch between today's way and the engine, for whoever develops it: {@code -Dzentix.law=new}; {@code -Dzentix.laws=true} has the engine there with nothing given to it but by tests. */
    public static final boolean ON = Boolean.getBoolean("zentix.laws") || "new".equals(System.getProperty("zentix.law"));

    /** The origin of causes that only foresee: a burst given by one is called off before it comes, and what was worked out for it serves the real one. None outlives a start. */
    public static final ResourceLocation AHEAD = Base.id("ahead");

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    private static final Supplier<AttachmentType<Of>> LAWS = ATTACHMENTS.register("laws", () -> AttachmentType.builder(() -> new Of()).build());

    /** What the laws have said lately, for all worlds: named by all it hangs on, blocks and distances, so it says nothing of a world and may be lost at any moment. */
    private static final Answers ANSWERS = new Answers();

    /** Null: what comes loose drops straight down, by the engine's own stand-in. Set as the mods are made. */
    static volatile @Nullable Flyer flyer;

    /** From now on he flies what comes loose. Before any world is opened. */
    public static void flies(Flyer by) {
        flyer = by;
    }

    /** What a block leaves that is only itself and has gone to bits there. */
    @FunctionalInterface
    public interface Leaves {
        void bits(ServerLevel level, Cause cause, BlockPos at, BlockState is);
    }

    /** Null: nothing. */
    static volatile @Nullable Leaves leaves;

    public static void leaves(Leaves by) {
        leaves = by;
    }

    private static final class Of {
        @Nullable LevelLaws laws;
    }

    public WorldLaws(IEventBus bus) {
        ATTACHMENTS.register(bus);
        if (!ON) return;
        Became.listen((level, at, was, is) -> {
            LevelLaws l = of(level);
            if (l != null) l.became(at, was);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, WorldLaws::opens);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            for (ServerLevel level : e.getServer().getAllLevels()) {
                LevelLaws l = of(level);
                if (l != null) l.close();
            }
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Save e) -> {
            if (e.getLevel() instanceof ServerLevel level && of(level) != null) of(level).saved();
        });
        NeoForge.EVENT_BUS.addListener((ChunkDataEvent.Load e) -> {
            if (e.getChunk() instanceof LevelChunk c && c.getLevel() instanceof ServerLevel level && of(level) != null) of(level).comes(c.getPos(), e.getData());
        });
        // last, so that the mark is on what is written
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ChunkDataEvent.Save e) -> {
            if (e.getLevel() instanceof ServerLevel level && of(level) != null) of(level).saving(e.getChunk().getPos(), e.getData());
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (e.getChunk() instanceof LevelChunk c && e.getLevel() instanceof ServerLevel level && of(level) != null) of(level).loaded(c);
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getChunk() instanceof LevelChunk c && e.getLevel() instanceof ServerLevel level && of(level) != null) of(level).unloaded(c);
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent e) -> {
            Entity.RemovalReason why = e.getEntity().getRemovalReason();
            if (why != null && why.shouldDestroy() && why != Entity.RemovalReason.CHANGED_DIMENSION && e.getLevel() instanceof ServerLevel level && of(level) != null) of(level).voice.gone(e.getEntity().getUUID());
        });
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new Substances.Reads()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> {
            if (asked) Why.register(e);
        });
        WorkBudget.lane(Base.id("laws"), 0, new WorkBudget.Share(1, 0, false), new Lane());
    }

    static @Nullable LevelLaws of(ServerLevel level) {
        return level.hasData(LAWS) ? level.getData(LAWS).laws : null;
    }

    private static void opens(LevelEvent.Load opened) {
        if (!(opened.getLevel() instanceof ServerLevel level)) return;
        var map = level.getChunkSource().chunkMap;
        Object storage = level.entityManager.permanentStorage;
        // without its place in the game's saving a cut of the power would have things twice: then this world goes without the engine
        if (!(map instanceof Keeper.Holder chunks && (Object) map.worker.storage instanceof Keeper.Holder regions && storage instanceof Lies.Holder things && storage instanceof EntityStorage e
                && (Object) e.simpleRegionStorage.worker.storage instanceof Keeper.Holder marks)) {
            Base.LOG.error("The engine of consequences is off in {}: another mod has changed how the game saves it", level.dimension().location());
            return;
        }
        LevelLaws l;
        try {
            l = new LevelLaws(level, (names, substances) -> new Run(Doors.with(new GameFacts(names, substances)), level.getMinBuildHeight(), level.getMaxBuildHeight(), ANSWERS, flyer != null));
        } catch (UncheckedIOException x) {
            // what it has saved stays as it is, for a version that can read it
            Base.LOG.error("The engine of consequences is off in {}: what it has saved cannot be read", level.dimension().location(), x);
            return;
        }
        level.getData(LAWS).laws = l;
        chunks.zentix$keep(l);
        regions.zentix$keep(l);
        // what lies about is saved by a worker of its own: its mark says no more than the log does by then
        marks.zentix$keep(l.things);
        things.zentix$lies(l.things);
    }

    /**
     * A charge goes off there in so many ticks. What follows comes later, never within this call; said ahead, it is worked out ahead.
     *
     * @param substance what it is made of
     */
    public static void burst(ServerLevel level, BlockPos at, String substance, double kg, Cause cause, int in) {
        LevelLaws l = of(level);
        if (l == null) throw new IllegalStateException("the engine is off");
        l.give(cause, in, deed -> Run.burst(deed, At.of(at.getX(), at.getY(), at.getZ()), substance, kg));
    }

    /** The same of a charge that has cut these blocks where it touched them, or that its body has flown through: its front finds them gone. In one tick at the soonest. */
    public static void burst(ServerLevel level, BlockPos at, String substance, double kg, Cause cause, int in, List<BlockPos> cut) {
        LevelLaws l = of(level);
        if (l == null) throw new IllegalStateException("the engine is off");
        if (!cut.isEmpty()) l.give(cause, Math.max(1, in) - 1, deed -> Run.bored(deed, cut.stream().mapToLong(p -> At.of(p.getX(), p.getY(), p.getZ())).toArray()));
        burst(level, at, substance, kg, cause, Math.max(1, in));
    }

    /** Whether the engine is in that world. */
    public static boolean there(ServerLevel level) {
        return of(level) != null;
    }

    /** Whether anything given in the name of that cause still goes on. */
    public static boolean goes(ServerLevel level, Cause cause) {
        LevelLaws l = of(level);
        return l != null && l.goes(cause);
    }

    /** How often a building's law has had to work since the start, and how often it was asked: what was foreseen rightly is asked again and not worked again. */
    public static long[] worked() {
        return new long[]{ANSWERS.worked, ANSWERS.asked};
    }

    /** What was said ahead in the name of that cause and has not gone off yet does not. Said again with the same cause, it has moved. */
    public static void off(ServerLevel level, Cause cause) {
        LevelLaws l = of(level);
        if (l != null) l.off(cause);
    }

    private static volatile boolean asked;

    /** Gives the server the command {@code /why}: why a block fell or broke. In a mod's constructor; however many ask, there is one. */
    public static void command() {
        asked = true;
    }

    /** Who does what of a burst the engine has no law for: its light, its sound, harm, trees and soil. */
    @FunctionalInterface
    public interface Burst {
        /**
         * A charge goes off in this tick, whoever gave it. Server thread.
         *
         * @param substance what it is made of; "heat": nothing but heat given at once
         * @param kg        of it; of heat as much as TNT with the same energy
         * @param spoken    the same as the mod has said it: whom it spares ({@code "creatures"}, one body by its id) stands there alone
         * @param given     by a mod; else it stood in the world and was struck, and is told of when that is known
         */
        void goesOff(ServerLevel level, BlockPos at, String substance, double kg, Cause cause, ua.zentix.laws.v1.Cause spoken, boolean given);
    }

    private static final List<Burst> BURSTS = new CopyOnWriteArrayList<>();

    /** At mod construction. */
    public static void onBurst(Burst does) {
        BURSTS.add(does);
    }

    static void goesOff(ServerLevel level, BlockPos at, String substance, double kg, Cause cause, ua.zentix.laws.v1.Cause spoken, boolean given) {
        for (Burst b : BURSTS) b.goesOff(level, at, substance, kg, cause, spoken, given);
    }

    /** Whether anything is under way in that world that can go on as it is. */
    public static boolean goes(ServerLevel level) {
        LevelLaws l = of(level);
        return l != null && l.goes();
    }

    /** What is due in all worlds, within the one budget of a tick. */
    private static final class Lane implements WorkBudget.Lane {
        /** One server runs in a game at a time; what it holds are measurements, not the world's state. */
        private final WorkClock clock = WorkClock.decaying(.5);
        private static final int WRITE = 0, SERVE = 1;

        @Override
        public boolean pending(MinecraftServer server) {
            for (ServerLevel level : server.getAllLevels()) if (of(level) != null && of(level).goes()) return true;
            return false;
        }

        @Override
        public WorkClock clock(MinecraftServer server) {
            return clock;
        }

        @Override
        public void work(MinecraftServer server, List<ServerLevel> levels, WorkClock clock) {
            for (ServerLevel level : levels) {
                LevelLaws l = of(level);
                if (l == null || !l.goes()) continue;
                l.serve(each(clock, SERVE));
                l.write(each(clock, WRITE));
            }
        }

        /** Asked before each unit, so the one before it is over. The last one's time is not told, which costs the estimate nothing. */
        private static BooleanSupplier each(WorkClock clock, int kind) {
            return new BooleanSupplier() {
                private boolean works;
                private long began;

                @Override
                public boolean getAsBoolean() {
                    if (works) clock.end(began, kind);
                    works = clock.canStart(kind);
                    began = clock.begin();
                    return works;
                }
            };
        }

        /** After the last world: all that was told since the last tick is of one moment. */
        @Override
        public void after(MinecraftServer server, List<ServerLevel> levels) {
            for (ServerLevel level : levels) if (of(level) != null) of(level).tick();
        }
    }
}
