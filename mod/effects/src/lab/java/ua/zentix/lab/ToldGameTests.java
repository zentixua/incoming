package ua.zentix.lab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.WorldRules;
import ua.zentix.base.inside.EventsCheck;
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.run.Blasts;
import ua.zentix.blast.run.Bursts;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.game.Cracks;
import ua.zentix.destruction.game.FallPackets;
import ua.zentix.destruction.run.Collapse;
import ua.zentix.destruction.run.Shown;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.world.LawsOf;

/**
 * What a player beside a burst is told of it, read from his own packets as his game reads them: bits and how fast they fly, the energy that broke something, by what was broken, cracks, and when each block goes. The same house is struck by
 * today's way and by the engine.
 */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class ToldGameTests {
    private interface Put {
        void at(int x, int y, int z, Block b);

        default void box(int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) at(x, y, z, b);
        }
    }

    /** @param at the charge, m from the corner of the land; {@code into}: the face it lies on */
    private record Scene(String name, Vec3 at, double kg, @Nullable Direction into, Consumer<Put> builds) {}

    private static void house(Put p, Block wall, Block floor, int storeys) {
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            p.box(0, y, 0, 10, y + 2, 8, wall);
            p.box(1, y, 1, 9, y + 2, 7, Blocks.AIR);
            p.box(0, y + 3, 0, 10, y + 3, 8, floor);
            for (int x = 2; x < 9; x += 3) {
                p.at(x, y + 1, 0, Blocks.GLASS);
                p.at(x, y + 1, 8, Blocks.GLASS);
            }
        }
        p.box(5, 0, 8, 5, 1, 8, Blocks.AIR);
    }

    /** As {@code six drone} has them: brick, floors of stone, windows, a wall across every eight; six storeys. */
    private static void flats(Put p) {
        for (int n = 0; n < 6; n++) for (int x = 0; x < 25; x++) for (int z = 0; z < 13; z++) {
            boolean side = x == 0 || z == 0 || x == 24 || z == 12, wall = side || x % 8 == 0 && z != 6;
            for (int k = 0; k < 3; k++) if (wall) p.at(x, 4 * n + k, z, side && k == 1 && (x + z) % 4 > 1 && x % 8 != 0 ? Blocks.GLASS : Blocks.BRICKS);
            p.at(x, 4 * n + 3, z, n == 5 ? Blocks.DEEPSLATE_TILES : Blocks.SMOOTH_STONE);
        }
    }

    private static final List<Scene> SCENES = List.of(
            new Scene("brick house, 19 kg before its wall", new Vec3(5.5, 1.5, -2.5), 19, null, p -> house(p, Blocks.BRICKS, Blocks.SMOOTH_STONE, 2)),
            new Scene("brick house, 8 kg on its wall", new Vec3(3.5, 1.5, -.1), 8, Direction.SOUTH, p -> house(p, Blocks.BRICKS, Blocks.SMOOTH_STONE, 2)),
            new Scene("wooden house, 4 kg inside", new Vec3(5.5, .5, 4.5), 4, null, p -> house(p, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS, 1)),
            new Scene("brick house of one storey, 19 kg inside", new Vec3(5.5, .5, 4.5), 19, null, p -> house(p, Blocks.BRICKS, Blocks.OAK_PLANKS, 1)),
            new Scene("flats, 19 kg in a room", new Vec3(11.5, 9.5, 3.5), 19, null, ToldGameTests::flats),
            new Scene("flats, 50 kg on the wall of the third storey", new Vec3(10.5, 9.5, -.3), 50, Direction.SOUTH, ToldGameTests::flats),
            new Scene("stone tower, 50 kg at its foot", new Vec3(5.5, .5, -1.5), 50, null, p -> house(p, Blocks.STONE_BRICKS, Blocks.OAK_PLANKS, 6)));

    /** What one way has told of one scene. */
    private static final class Heard {
        final Map<Integer, Shown> falls = new HashMap<>();
        final Map<Material, double[]> bits = new LinkedHashMap<>();
        /** Blocks that leave whole, and the sum of their speeds, m/s. */
        final Map<Material, double[]> whole = new LinkedHashMap<>();
        private final Map<Shown, Set<Integer>> known = new IdentityHashMap<>();
        final Map<Material, Integer> of = new LinkedHashMap<>();
        final Map<Material, Double> broke = new LinkedHashMap<>();
        /** Ticks after the burst, of each block that left the world. */
        final List<Integer> left = new ArrayList<>();
        /** Where what left had stood, and what of it has given dust. */
        final Set<BlockPos> places = new HashSet<>(), gives = new HashSet<>();
        int burst = -1, now, cracks, bytes;

        void hears(ServerLevel level, Object packet) {
            EventsCheck.Told t = EventsCheck.told(level, packet, FallPackets.FALL);
            if (t != null) {
                FallPackets.Whole w = (FallPackets.Whole) t.state();
                Shown s = new Shown(w.origin().getX(), w.origin().getY(), w.origin().getZ());
                s.read(w.told());
                falls.put(t.id(), s);
                takes(s);
            }
            for (EventsCheck.News i : EventsCheck.news(packet, FallPackets.TICK)) {
                Shown s = falls.get((int) i.of());
                if (s == null) continue;
                bytes += i.what().length;
                s.read(i.what());
                takes(s);
            }
        }

        private void takes(Shown s) {
            // a fall's pieces have numbers of its own
            for (Shown.Part q : s.parts.values()) if (q.from < 0 && known.computeIfAbsent(s, k -> new HashSet<>()).add(q.id)) {
                double v = q.speed(new Vector3f()).length();
                for (int b : q.block) {
                    double[] to = whole.computeIfAbsent(of(s, b), m -> new double[2]);
                    to[0]++;
                    to[1] += v;
                }
            }
            for (Shown.Bit b : s.bits) {
                double[] to = bits.computeIfAbsent(of(s, b.block()), m -> new double[2]);
                to[0]++;
                to[1] += b.speed().length();
            }
            for (Collapse.Blow b : s.blows) if (b.broke() > 0) {
                broke.merge(of(s, b.block()), (double) b.broke(), Double::sum);
                gives.add(new BlockPos(s.fromX[b.block()], s.fromY[b.block()], s.fromZ[b.block()]));
            }
            for (int i = 0; i < s.left.size(); i++) {
                int b = s.left.getInt(i);
                left.add(now - burst);
                of.merge(of(s, b), 1, Integer::sum);
                places.add(new BlockPos(s.fromX[b], s.fromY[b], s.fromZ[b]));
            }
            s.left.clear();
            s.bits.clear();
            s.blows.clear();
            s.lies.clear();
        }

        private static Material of(Shown s, int block) {
            return BlockFacts.of(Block.stateById(s.state[block])).material();
        }

        String says() {
            StringBuilder b = new StringBuilder();
            bits.forEach((m, v) -> b.append(String.format(Locale.ROOT, " %s %.0f at %.0f m/s,", m.name(), v[0], v[1] / v[0])));
            b.append(" whole:");
            whole.forEach((m, v) -> b.append(String.format(Locale.ROOT, " %s %.0f at %.0f m/s,", m.name(), v[0], v[1] / v[0])));
            StringBuilder k = new StringBuilder();
            broke.forEach((m, v) -> k.append(String.format(Locale.ROOT, " %s %.0f,", m.name(), v / 1000)));
            int[] l = left.stream().mapToInt(i -> i).sorted().toArray();
            return String.format(Locale.ROOT, "%d blocks left, ticks %s; bits:%s broke kJ:%s %d cracked; %d bytes", l.length, l.length == 0 ? "-" : l[0] + " " + l[l.length / 2] + " " + l[l.length * 9 / 10] + " " + l[l.length - 1], b, k, cracks, bytes);
        }
    }

    /** All at once, each pair far from the others and with a player of its own. */
    @GameTest(template = "pad", batch = "told_same", timeoutTicks = 6000)
    public static void theEngineTellsAPlayerAsMuchAsToday(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        boolean was = Bursts.on;
        Own.after(test, () -> Bursts.on = was);
        Own.paced(test);
        int n = 2 * SCENES.size();
        Heard[] all = new Heard[n];
        List<Map<BlockPos, BlockState>> stood = new ArrayList<>();
        int[] tick = {0}, still = {0};
        for (int i = 0; i < n; i++) {
            Scene s = SCENES.get(i / 2);
            BlockPos at = RuinGameTests.land(test, 250 + i);
            s.builds.accept((x, y, z, b) -> level.setBlock(at.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            Map<BlockPos, BlockState> m = new HashMap<>();
            for (BlockPos p : BlockPos.betweenClosed(at, at.offset(25, 30, 13))) if (!level.getBlockState(p).isAir()) m.put(p.immutable(), level.getBlockState(p));
            stood.add(m);
            Heard h = all[i] = new Heard();
            Own.listener(test, "told" + i, packet -> h.hears(level, packet)).teleportTo(at.getX() + 5, at.getY() + 6, at.getZ() - 20);
        }
        test.onEachTick(() -> {
            tick[0]++;
            for (Heard h : all) h.now = tick[0];
        });
        // the switch is one for all: today's are counted in the tick they are asked in, and only then the engine's are given
        for (int way = 0; way < 2; way++) for (int k = 0; k < SCENES.size(); k++) {
            int i = 2 * k + way;
            test.runAfterDelay(20 + 20 * way, () -> {
                Bursts.on = i % 2 == 1;
                all[i].burst = tick[0];
                Scene s = SCENES.get(i / 2);
                Detonation d = Detonation.of(Vec3.atLowerCornerOf(RuinGameTests.land(test, 250 + i)).add(s.at), s.kg, Cause.of(Base.id("lab_told"), null, null, WorldRules.ALL));
                (s.into == null ? d : d.on(s.into, 0)).go(level);
            });
        }
        test.succeedWhen(() -> {
            boolean works = tick[0] < 80 || Blasts.ALL.bursts(level).busy();
            for (int i = 0; i < n; i++) works |= Destruction.falls(level, RuinGameTests.land(test, 250 + i), 64);
            still[0] = works ? 0 : still[0] + 1;
            test.assertTrue(still[0] > 40, "at work");
            List<String> wrong = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Heard h = all[i];
                String name = (i % 2 == 0 ? "today " : "engine ") + SCENES.get(i / 2).name;
                h.cracks = Cracks.in(level, new BoundingBox(RuinGameTests.land(test, 250 + i)).inflatedBy(40)).size();
                List<BlockPos> silent = stood.get(i).entrySet().stream().filter(e -> level.getBlockState(e.getKey()) != e.getValue() && !h.places.contains(e.getKey())).map(Map.Entry::getKey).toList();
                if (still[0] == 41) Base.LOG.info("TOLD {}: {}; {} went untold", name, h.says(), silent.size());
                // today's far panes go by the sweep, which tells by itself
                if (i % 2 == 1 && !silent.isEmpty()) wrong.add(name + ": " + silent.size() + " went and no player was told, the first a " + stood.get(i).get(silent.getFirst()));
            }
            for (int k = 0; k < SCENES.size(); k++) {
                Heard today = all[2 * k], engine = all[2 * k + 1];
                String name = SCENES.get(k).name;
                if (engine.left.isEmpty()) {
                    wrong.add(name + ": nothing is told");
                    continue;
                }
                // the two take different walls: how much goes is the law's to say, what a block of a stuff gives is not, but for how hard it came down: a third of today's has been seen, where a house sinks and does not drop
                for (Material m : engine.broke.keySet()) {
                    // of a few it is chance: one that only lost its hold gives little, one that was thrown much
                    if (!today.broke.containsKey(m) || m.natural() || Math.min(today.of.getOrDefault(m, 0), engine.of.getOrDefault(m, 0)) < 5) continue;
                    double a = today.broke.get(m) / Math.max(1, today.of.getOrDefault(m, 0)), b = engine.broke.get(m) / Math.max(1, engine.of.getOrDefault(m, 0));
                    // the law throws a wall of a room slower than today's does, 5 m/s for 16, and dust goes by that too
                    if (b < .25 * a) wrong.add(String.format(Locale.ROOT, "%s: %.1f kJ of dust a block of %s for %.1f", name, b / 1000, m.name(), a / 1000));
                }
            }
            // in one house the law may bend nothing far enough to be seen
            int today = 0, engine = 0;
            for (int i = 0; i < n; i++) if (i % 2 == 0) today += all[i].cracks; else engine += all[i].cracks;
            if (engine < today / 4) wrong.add(engine + " cracks in all for " + today);
            test.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        });
    }

    /** A charge given to the engine alone, which has a hole through the wall: the block that is in bits at once is told like those that fly, and what holds is cracked by the engine's own word. */
    @GameTest(template = "pad", batch = "told_alone", timeoutTicks = 3000)
    public static void whatIsInBitsAtOnceIsToldToo(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos at = RuinGameTests.land(test, 270), hole = at.offset(3, 1, 0);
        house((x, y, z, b) -> level.setBlock(at.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE), Blocks.BRICKS, Blocks.SMOOTH_STONE, 2);
        Map<BlockPos, BlockState> stood = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(at, at.offset(10, 8, 8))) if (!level.getBlockState(p).isAir()) stood.put(p.immutable(), level.getBlockState(p));
        Heard h = new Heard();
        Own.listener(test, "told_alone", packet -> h.hears(level, packet)).teleportTo(at.getX() + 5, at.getY() + 6, at.getZ() - 20);
        test.runAfterDelay(20, () -> {
            Deed d = LawsOf.level(level).give(Gift.at(LawsOf.spot(level, at.offset(3, 1, -2)), 0, LawsOf.cause(level, Cause.of(Base.id("lab_told"), null, null, WorldRules.ALL))).put("tnt", 8), .1);
            LawsOf.pierced(level, d, List.of(hole));
        });
        int[] still = {0};
        test.succeedWhen(() -> {
            still[0] = level.getBlockState(hole).isAir() && !Destruction.falls(level, at, 64) ? still[0] + 1 : 0;
            test.assertTrue(still[0] > 60, "at work");
            List<BlockPos> silent = stood.entrySet().stream().filter(e -> level.getBlockState(e.getKey()) != e.getValue() && !h.places.contains(e.getKey())).map(Map.Entry::getKey).toList();
            int cracks = Cracks.in(level, new BoundingBox(at).inflatedBy(20)).size();
            if (still[0] == 61) Base.LOG.info("TOLD alone: {}; {} cracked, {} went untold", h.says(), cracks, silent.size());
            test.assertTrue(h.gives.contains(hole), "the block the charge has crushed gave no dust");
            test.assertTrue(silent.isEmpty(), silent.size() + " went and no player was told");
            test.assertTrue(cracks > 0, "nothing is cracked");
        });
    }
}
