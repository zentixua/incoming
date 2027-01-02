package ua.zentix.incoming.gametest;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.OwnExplosions;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.NuclearWarhead;
import ua.zentix.incoming.strike.RoundRef;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.StrikeWiring;
import ua.zentix.incoming.warhead.Warheads;
import ua.zentix.laws.v1.Gift;
import ua.zentix.world.LawsOf;
import ua.zentix.world.WorldLaws;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

/**
 * Our questions to claim protection beside the real mods that hear them: a claim mod keeps its claims, a mod that answers explosions with effects
 * of its own stays quiet, and how often either is asked ({@code CLAIMMODS} in the log). Only with one of them beside ours:
 * {@code ./gradlew runGameTestServer -PworldMods -PgametestBeside=opac,shrapnel '-PgametestOnly=claimmods_.*'}, or {@code -PwithFtbChunks}.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ClaimModsGameTests {
    private static final List<String> CLAIMS = List.of("ftbchunks", "openpartiesandclaims"), LOUD = List.of("shrapnelexplosionsmod", "explosionoverhaul", "tntlogic");

    private ClaimModsGameTests() {}

    private static boolean loaded(List<String> ids) {
        return ids.stream().anyMatch(ModList.get()::isLoaded);
    }

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> out = new ArrayList<>();
        if (!loaded(CLAIMS) && !loaded(LOUD)) return out;
        add(out, "missile", 20000, h -> ground(h, ClaimModsGameTests::missile));
        add(out, "fire", 20000, h -> ground(h, ClaimModsGameTests::fire));
        if (ModList.get().isLoaded("zentix_explosions")) add(out, "tnt", 20000, h -> ground(h, ClaimModsGameTests::tnt));
        if (WorldLaws.ON) add(out, "engine", 20000, h -> ground(h, ClaimModsGameTests::engine));
        // at the pace of the game: a minute
        add(out, "nuke", 1200, ClaimModsGameTests::nuke);
        return out;
    }

    private static void add(List<TestFunction> out, String name, int ticks, Consumer<GameTestHelper> test) {
        out.add(new TestFunction("claimmods_" + name, "claimmods." + name, "incoming:range", Rotation.NONE, ticks, 0, true, true, 1, 1, true, test));
    }

    private interface Harm {
        /** @param edge local x where the claim ends; what must end before the blocks are counted is added to {@code busy} */
        String on(GameTestHelper h, int edge, List<Entity> busy);
    }

    private static String missile(GameTestHelper h, int edge, List<Entity> busy) {
        for (BlockPos at : List.of(new BlockPos(edge - 2, 12, 20), new BlockPos(edge + 3, 12, 40))) {
            Entity body = ua.zentix.incoming.registry.ModEntities.CRUISE_MISSILE.get().create(h.getLevel());
            body.setDeltaMovement(0, -1, 0);
            Warheads.detonate(h.getLevel(), WeaponType.MISSILE, Vec3.atBottomCenterOf(h.absolutePos(at)), body, null, RoundRef.of(UUID.randomUUID(), 0, "claimmods"));
        }
        return "missile";
    }

    /** The engine of consequences: its own way to ask and to write, its pieces that come down on the other side of the edge. */
    private static String engine(GameTestHelper h, int edge, List<Entity> busy) {
        for (BlockPos at : List.of(new BlockPos(edge - 2, 12, 20), new BlockPos(edge + 1, 12, 40)))
            LawsOf.level(h.getLevel()).give(Gift.at(LawsOf.spot(h.getLevel(), h.absolutePos(at)), 0, LawsOf.cause(h.getLevel(), StrikeWiring.cause(StrikeRules.ALL, null, ua.zentix.incoming.registry.ModEntities.CRUISE_MISSILE.get()))).put("tnt", 200), .05);
        return "engine";
    }

    private static String tnt(GameTestHelper h, int edge, List<Entity> busy) {
        for (BlockPos at : List.of(new BlockPos(edge - 2, 12, 20), new BlockPos(edge + 1, 12, 40))) {
            Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(at));
            PrimedTnt tnt = new PrimedTnt(h.getLevel(), c.x, c.y, c.z, null);
            tnt.setDeltaMovement(Vec3.ZERO);
            tnt.setFuse(5);
            h.getLevel().addFreshEntity(tnt);
            busy.add(tnt);
        }
        return "tnt";
    }

    /** The plank roof across the edge, lit on both sides of it; as a strike's fire, so it has a source by either claim mod's rule. */
    private static String fire(GameTestHelper h, int edge, List<Entity> busy) {
        ServerLevel level = h.getLevel();
        GameRules.BooleanValue rule = level.getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        boolean was = rule.get();
        rule.set(true, level.getServer());
        StrikeGameTests.afterTest(h, () -> rule.set(was, level.getServer()));
        var cause = StrikeWiring.cause(StrikeRules.ALL, null, ua.zentix.incoming.registry.ModEntities.CRUISE_MISSILE.get());
        for (int x : new int[]{edge - 3, edge + 2}) for (int z = 37; z <= 43; z += 3) Fires.light(level, h.absolutePos(new BlockPos(x, 16, z)), cause);
        return "fire";
    }

    private static void ground(GameTestHelper h, Harm harm) {
        ServerLevel level = h.getLevel();
        int edge = ClaimGameTests.edge(h);
        LongOpenHashSet west = ClaimGameTests.claimWest(h, edge);
        ClaimGameTests.arena(h, edge);
        boolean claims = loaded(CLAIMS);
        if (claims) claim(h, west);
        Map<BlockPos, BlockState> was = RuleGameTests.snapshot(h);
        Ear ear = new Ear(h);
        List<Entity> busy = new ArrayList<>();
        String what = harm.on(h, edge, busy);
        long start = level.getGameTime();
        h.startSequence().thenWaitUntil(() -> {
            if (WorldLaws.goes(level)) {
                // it works beside the ticks, which go by here as fast as they can
                LockSupport.parkNanos(5_000_000);
                h.fail("the engine is at work");
            }
            h.assertTrue(level.getGameTime() > start + 40 && busy.stream().allMatch(Entity::isRemoved) && StrikeWorld.get(level).idle(), "still going off");
            h.assertTrue(was.keySet().stream().noneMatch(p -> Fires.burns(level, h.absolutePos(p))), "still burning");
        }).thenIdle(40).thenExecute(() -> {
            int inside = 0, outside = 0;
            for (var e : was.entrySet()) {
                if (h.getBlockState(e.getKey()).equals(e.getValue())) continue;
                BlockPos at = h.absolutePos(e.getKey());
                if (west.contains(ChunkPos.asLong(at.getX() >> 4, at.getZ() >> 4))) inside++;
                else outside++;
            }
            ear.tell(what, inside, outside);
            if (claims) h.assertTrue(inside == 0, inside + " blocks changed in the claim");
            else h.assertTrue(inside > 5, "only " + inside + " blocks changed west of the edge");
            h.assertTrue(outside > 5, "only " + outside + " blocks changed east of the edge");
            ear.quiet(h);
        }).thenSucceed();
    }

    private static void nuke(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        BlockPos centre = NuclearGameTests.CENTER;
        LevelChunk home = level.getChunkAt(h.absolutePos(centre)), beside = level.getChunkAt(h.absolutePos(centre.east(16)));
        ClaimGameTests.glassIn(h, home);
        BlockPos glass = ClaimGameTests.glassIn(h, beside);
        Map<BlockPos, BlockState> was = ClaimGameTests.chunkBlocks(level, home), wasBeside = ClaimGameTests.chunkBlocks(level, beside);
        boolean claims = loaded(CLAIMS);
        if (claims) claim(h, LongOpenHashSet.of(home.getPos().toLong()));
        Ear ear = new Ear(h);
        StrikeGameTests.afterTest(h, () -> NuclearStrikes.resetForTest(level));
        Detonation d = NuclearWarhead.detonate(level, Vec3.atBottomCenterOf(h.absolutePos(centre)), 1, false, null, 0.1f);
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(ClaimGameTests.scarred(level, home, d) && ClaimGameTests.scarred(level, beside, d), "ruins not done yet");
            h.assertTrue(level.getBlockState(glass).isAir(), "the chunk beside kept its glass");
        }).thenExecute(() -> {
            int inside = FtbChunksGameTests.changed(level, was), outside = FtbChunksGameTests.changed(level, wasBeside);
            ear.tell("nuke", inside, outside);
            h.assertTrue(claims ? inside == 0 : inside > 5, inside + " blocks changed in the " + (claims ? "claimed" : "open") + " chunk");
            ear.quiet(h);
        }).thenSucceed();
    }

    private static void claim(GameTestHelper h, LongOpenHashSet chunks) {
        if (ModList.get().isLoaded("ftbchunks")) FtbChunksGameTests.claimForTest(h, chunks);
        else Opac.claim(h, chunks);
    }

    /** Loaded only with Open Parties and Claims there. */
    private static final class Opac {
        static void claim(GameTestHelper h, LongOpenHashSet chunks) {
            var manager = xaero.pac.common.server.api.OpenPACServerAPI.get(h.getLevel().getServer()).getServerClaimsManager();
            var dimension = h.getLevel().dimension().location();
            UUID owner = UUID.randomUUID();
            for (long c : chunks) if (manager.claim(dimension, owner, -1, ChunkPos.getX(c), ChunkPos.getZ(c), false) == null) throw new IllegalStateException("not claimed");
            StrikeGameTests.afterTest(h, () -> chunks.forEach(c -> manager.unclaim(dimension, ChunkPos.getX(c), ChunkPos.getZ(c))));
        }
    }

    /** What the other mods hear and do while a test runs. */
    private static final class Ear {
        private static Ear now;
        private int questions, places, others;
        /** A question is going round, between our first listener and our last. */
        private boolean asking;
        private final Map<String, Integer> joined = new TreeMap<>(), askers = new TreeMap<>();

        Ear(GameTestHelper h) {
            if (now == null) {
                NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ExplosionEvent.Detonate e) -> {
                    if (OwnExplosions.question(e.getExplosion())) {
                        now.asking = true;
                        now.questions++;
                        now.places += e.getAffectedBlocks().size();
                        now.askers.merge(asker(), 1, Integer::sum);
                    } else now.others++;
                });
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ExplosionEvent.Detonate e) -> now.asking = false);
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (EntityJoinLevelEvent e) -> {
                    if (now.asking && !e.getLevel().isClientSide()) now.joined.merge(BuiltInRegistries.ENTITY_TYPE.getKey(e.getEntity().getType()).toString(), 1, Integer::sum);
                });
            }
            now = this;
        }

        /** Who of ours asked: the first frames above the question itself. */
        private static String asker() {
            return StackWalker.getInstance().walk(s -> s.map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName())
                    .filter(f -> !f.matches("(Ear|ClaimModsGameTests|EventBus|EventHooks|ConsumerEventHandler|ListenerList|Claims|BlockWriter|ClaimAsk|BlockGate|StrikeClaims|NuclearClaims|Writes).*"))
                    .filter(f -> !f.contains("ambda") && !f.contains("Handler") && !f.matches(".*\\.(forEach|run|accept)"))
                    .limit(2).reduce((a, b) -> a + " < " + b).orElse("?"));
        }

        void tell(String what, int inside, int outside) {
            Incoming.LOG.info("CLAIMMODS {} | beside {} | inside {} | outside {} | questions {} ({} places) | explosions {} | by questions {} | askers {}", what,
                    ModList.get().getMods().stream().map(m -> m.getModId()).filter(m -> CLAIMS.contains(m) || LOUD.contains(m)).toList(), inside, outside, questions, places, others, joined, askers);
        }

        /** An explosion is answered as its author has it; a question by nothing. */
        void quiet(GameTestHelper h) {
            h.assertTrue(joined.isEmpty(), "questions to claims brought into the world " + joined);
        }
    }
}
