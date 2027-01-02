package ua.zentix.incoming.exam;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.blast.run.Blasts;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.StrikeWorld;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * The exam every part of the engine has to pass, played by tools/exam.py on a dedicated server of its own; off without {@code -Dincoming.exam=<regex of scenes>}. Each scene has flat ground to itself, a thousand blocks from
 * the next: it is built, left alone, struck and watched till nothing has moved for two seconds; then what was lost, what lies, hangs and burns, when it happened and what the ticks took goes as a line into
 * {@code -Dincoming.exam.out}. Nothing is judged here.
 * <p>{@code -Dincoming.exam.cut=<tick>:stop|kill}: the server ends so many ticks after the cause, in order or as if its plug were pulled, right after a save; {@code -Dincoming.exam.resume=true} on the same world then watches
 * the rest and tells the whole.
 */
@Mod(Incoming.MOD_ID)
public final class Exam {
    private static final String CHOSEN = System.getProperty("incoming.exam", "");
    private static final Path OUT = Path.of(System.getProperty("incoming.exam.out", "exam.jsonl"));
    private static final int REPEAT = Integer.getInteger("incoming.exam.repeat", 1);
    private static final String CUT = System.getProperty("incoming.exam.cut", "");
    private static final boolean RESUME = Boolean.getBoolean("incoming.exam.resume");
    private static final int APART = 1024, REST = 30, QUIET = 40;

    /** Time the game spent in this tick on writing away chunks that were let go, ns. */
    public static long spare;

    private enum Now { WAIT, LOAD, REST, WATCH }

    private List<Scene> scenes;
    private Now now = Now.WAIT;
    private int next, pass = -1, tick, quiet;
    private Scene scene;
    private Stage stage;
    private Land before, last, seen;
    private BitSet hung;
    /** Taken out by hand: not lost. */
    private final BitSet byHand = new BitSet();
    private int bursts;
    private long stayed;
    private boolean crowded;
    private long from, spent, work0;
    private double rest, restWork;
    private double[] ms = new double[1 << 14];
    /** Work since the cause, ms, at every tenth tick. */
    private double[] works = new double[1 << 11];
    private int lit, most, pieces, every;
    private int[] lostBy = new int[1 << 14];
    private final Map<Long, Long> threads = new java.util.HashMap<>();
    private long worked;
    private boolean acted;
    private String failed;

    public Exam() {
        if (CHOSEN.isEmpty()) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> {
            from = System.nanoTime();
            spare = 0;
            try {
                act();
            } catch (RuntimeException x) {
                Incoming.LOG.error("exam: {} failed", scene.id(), x);
                failed = x.toString();
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> {
            double took = (System.nanoTime() - from - spare) / 1e6;
            long own = threadTime() - spare;
            try {
                after(e.getServer(), took);
            } catch (RuntimeException | IOException x) {
                Incoming.LOG.error("exam: {} failed", scene == null ? "" : scene.id(), x);
                if (scene == null || stage == null) Runtime.getRuntime().halt(3);
                failed = x.toString();
                end();
            }
            spent += threadTime() - own;
        });
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Start e) -> bursts++);
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> {
            if (stage == null || e.getLevel() != stage.l || stage.claims.isEmpty()) return;
            e.getAffectedBlocks().removeIf(p -> stage.claims.stream().anyMatch(c -> c.test(p)));
            e.getAffectedEntities().removeIf(b -> stage.claims.stream().anyMatch(c -> c.test(b.blockPosition())));
        });
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (now == Now.WATCH && e.getEntity() instanceof FallingBlockEntity) pieces++;
        });
    }

    /** The cause, and what comes later in the scene, at the start of a tick: what it costs is a part of that tick. */
    private void act() {
        if (now != Now.WATCH || scene == null) return;
        if (tick == -1) scene.act().on(stage);
        else {
            Runnable due = stage.later.remove(tick + 1);
            if (due != null) due.run();
        }
    }

    private static long threadTime() {
        return ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
    }

    /** Work of every Java thread since the exam began, ns: neither the compiler's nor the collector's; what a thread did in its last half second before it ended is not seen. */
    private long work() {
        var b = ManagementFactory.getThreadMXBean();
        for (long id : b.getAllThreadIds()) {
            long t = b.getThreadCpuTime(id);
            if (t > 0) worked += t - threads.getOrDefault(id, 0L);
            if (t > 0) threads.put(id, t);
        }
        return worked;
    }

    private void start(MinecraftServer server) {
        ServerLevel l = server.overworld();
        var rules = l.getGameRules();
        for (var r : List.of(GameRules.RULE_DOMOBSPAWNING, GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_DAYLIGHT, GameRules.RULE_DO_PATROL_SPAWNING, GameRules.RULE_DO_TRADER_SPAWNING)) rules.getRule(r).set(false, server);
        l.setDayTime(6000);
        l.setWeatherParameters(1 << 20, 0, false, false);
        Pattern which = Pattern.compile(CHOSEN);
        list();
        scenes = Scenes.all().stream().filter(s -> which.matcher(s.id()).matches()).toList();
        if (scenes.isEmpty()) throw new IllegalStateException("no scene " + CHOSEN);
        join(server);
        // the first bursts read and compile what they need: played aside, not told
        if (RESUME || !CUT.isEmpty()) pass = 0;
        begin(server);
    }

    private static void join(MinecraftServer server) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "bench player Watcher 0 80 0");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamemode creative Watcher");
    }

    /** What there is, for tools/exam.py to choose from. */
    private static void list() {
        StringBuilder all = new StringBuilder("[");
        for (Scene s : Scenes.all()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", s.id());
            o.addProperty("parts", s.parts());
            o.addProperty("quick", s.quick());
            all.append(all.length() > 1 ? ",\n" : "").append(o);
        }
        try {
            Files.writeString(OUT.resolveSibling("scenes.json"), all + "]\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A player of flesh, or the game lets nothing grow, decay or catch by chance round him; he flies. */
    private static void aloft(MinecraftServer server) {
        for (var p : server.getPlayerList().getPlayers()) {
            p.getAbilities().flying = true;
            p.setNoGravity(true);
            p.setDeltaMovement(0, 0, 0);
        }
    }

    private List<Scene> played() {
        return pass < 0 ? Scenes.warm() : scenes;
    }

    private void begin(MinecraftServer server) {
        while (next == played().size()) {
            next = 0;
            if (++pass == REPEAT) {
                write(new JsonObject(), "done");
                server.halt(false);
                now = Now.WAIT;
                scenes = List.of();
                scene = null;
                return;
            }
        }
        scene = played().get(next++);
        ServerLevel l = scene.parts().endsWith("end") ? server.getLevel(net.minecraft.world.level.Level.END) : server.overworld();
        // a place of its own, the same in every run
        int n = Scenes.number(scene);
        BlockPos o = new BlockPos(8 + APART * (n % 40), l.getMinBuildHeight() + 125, 8 + APART * (n / 40 + 8 * (pass + 1)));
        stage = new Stage(l, o, Way.chosen());
        failed = null;
        acted = false;
        force(true);
        for (var p : server.getPlayerList().getPlayers()) p.teleportTo(l, o.getX() + .5, o.getY() + scene.up() + 20, o.getZ() + .5, 0, 0);
        aloft(server);
        now = Now.LOAD;
        tick = 0;
    }

    /** Blocks round the middle that are kept: all that the player over it is sent, so that the game makes no ground while the scene plays. */
    private int reach() {
        return Math.max(scene.half() + 40, 112);
    }

    /** Whether a burst of any scene is still being worked. */
    private static boolean at(MinecraftServer server) {
        for (ServerLevel l : server.getAllLevels()) if (Blasts.ALL.waiting(l) > 0 || Blasts.ALL.bursts(l).busy()) return true;
        return false;
    }

    private void force(boolean on) {
        int r = reach();
        for (int x = stage.o.getX() - r >> 4; x <= stage.o.getX() + r >> 4; x++) for (int z = stage.o.getZ() - r >> 4; z <= stage.o.getZ() + r >> 4; z++) {
            stage.l.setChunkForced(x, z, on);
            stage.held.add(net.minecraft.world.level.ChunkPos.asLong(x, z));
        }
    }

    private boolean loaded() {
        int r = reach() - 24;
        for (int x = stage.o.getX() - r >> 4; x <= stage.o.getX() + r >> 4; x++) for (int z = stage.o.getZ() - r >> 4; z <= stage.o.getZ() + r >> 4; z++) if (!stage.l.isPositionEntityTicking(new BlockPos(x << 4, 0, z << 4))) return false;
        return true;
    }

    private AABB box() {
        return AABB.encapsulatingFullBlocks(before.from, before.from.offset(before.w - 1, before.h - 1, before.d - 1));
    }

    private Path kept() {
        return OUT.resolveSibling(scene.id() + ".before");
    }

    private void after(MinecraftServer server, double took) throws IOException {
        if (scenes == null) {
            if (server.getTickCount() > 40) start(server);
            return;
        }
        if (scene == null) return;
        tick++;
        switch (now) {
            case WAIT -> {}
            case LOAD -> {
                if (!loaded()) {
                    if (tick > 2400) throw new IllegalStateException("the ground is not there");
                    return;
                }
                // what the scene before could not end is no burden of this one; for five minutes, then it has to live with it and says so
                if (!RESUME && at(server) && tick < 6000) return;
                crowded = tick >= 6000;
                int r = scene.half();
                before = new Land(stage.o.offset(-r, -scene.down(), -r), 2 * r + 1, scene.up() + scene.down(), 2 * r + 1);
                if (RESUME) {
                    try (var in = new DataInputStream(new java.io.BufferedInputStream(Files.newInputStream(kept())))) {
                        for (int i = 0; i < before.ids.length; i++) before.ids[i] = in.readInt();
                        int lostThen = in.readInt(), litThen = in.readInt();
                        stage.asked.put("lost at the cut", () -> lostThen);
                        stage.asked.put("lit at the cut", () -> litThen);
                        for (int n = in.readInt(); n > 0; n--) {
                            String name = in.readUTF();
                            List<BlockPos> at = new java.util.ArrayList<>();
                            for (int k = in.readInt(); k > 0; k--) at.add(BlockPos.of(in.readLong()));
                            stage.zone(name, at);
                        }
                        for (int n = in.readInt(); n > 0; n--) stage.count(in.readUTF(), BuiltInRegistries.ITEM.byId(in.readInt()));
                    }
                    begun(true);
                    acted = true;
                    return;
                }
                stage.l.random.setSeed(7919L * (pass + 2) + Scenes.number(scene));
                scene.build().on(stage);
                // a map's sand has lain for years
                stage.l.getBlockTicks().clearArea(new BoundingBox(stage.o.getX() - r, stage.l.getMinBuildHeight(), stage.o.getZ() - r, stage.o.getX() + r, stage.l.getMaxBuildHeight() - 1, stage.o.getZ() + r));
                now = Now.REST;
                tick = 0;
                rest = 0;
            }
            case REST -> {
                if (tick == REST) work0 = work() - spent;
                if (tick > REST) rest += took / REST;
                if (tick < 2 * REST) return;
                restWork = (work() - spent - work0) / 1e6 / REST;
                before.read(stage.l);
                begun(false);
            }
            case WATCH -> watch(server, took);
        }
    }

    private void begun(boolean already) {
        hung = before.hanging(new BitSet());
        last = before.like();
        System.arraycopy(before.ids, 0, last.ids, 0, last.ids.length);
        seen = before.like();
        System.arraycopy(before.ids, 0, seen.ids, 0, seen.ids.length);
        every = 2 * Math.clamp(before.ids.length / 250_000, 1, 8);
        now = Now.WATCH;
        tick = already ? 0 : -1;
        quiet = lit = most = pieces = 0;
        if (!already) bursts = 0;
        stayed = 0;
        byHand.clear();
        work0 = work() - spent;
        Arrays.fill(lostBy, 0);
    }

    private void watch(MinecraftServer server, double took) throws IOException {
        if (tick == 0) {
            acted = true;
            for (BlockPos p : stage.taken) byHand.set(before.at(p));
            return;
        }
        if (tick == ms.length) ms = Arrays.copyOf(ms, 2 * tick);
        if (lostBy.length < ms.length) lostBy = Arrays.copyOf(lostBy, ms.length);
        ms[tick] = took;
        if (!CUT.isEmpty() && tick == Integer.parseInt(CUT.split(":")[0])) {
            cut(server, CUT.endsWith("kill"));
            if (scene == null) return;
        }
        ServerLevel l = stage.l;
        quiet++;
        lostBy[tick] = lostBy[tick - 1];
        if (tick % every == 0) {
            seen.read(l);
            int n = 0;
            boolean same = true;
            for (int i = 0; i < seen.ids.length; i++) {
                if (seen.ids[i] != last.ids[i]) {
                    same &= !changed(seen.ids[i], last.ids[i]);
                    last.ids[i] = seen.ids[i];
                }
                if (seen.ids[i] != before.ids[i] && Land.matter(before.ids[i]) && changed(before.ids[i], seen.ids[i]) && !byHand.get(i)) n++;
            }
            lostBy[tick] = n;
            // later the same may have fallen into its place
            if (tick <= 4) stayed = stage.taken.stream().filter(p -> !changedAt(p)).count();
            if (!same) quiet = 0;
        }
        if (tick % 10 == 0) {
            if (tick / 10 == works.length) works = Arrays.copyOf(works, 2 * works.length);
            works[tick / 10] = (work() - spent - work0) / 1e6;
            int burning = 0;
            for (BlockPos p : BlockPos.betweenClosed(before.from, before.from.offset(before.w - 1, before.h - 1, before.d - 1))) {
                if (burning > 4000) break;
                int i = before.at(p);
                if (seen.ids[i] != 0 && Fires.burns(l, p)) burning++;
            }
            lit = burning;
            most = Math.max(most, burning);
        }
        boolean busy = Blasts.ALL.waiting(l) > 0 || Blasts.ALL.bursts(l).busy() || !StrikeWorld.get(l).idle() || Destruction.falls(l, stage.o, scene.half() + 32)
                || !l.getEntitiesOfClass(Entity.class, box().inflate(16), x -> x instanceof PrimedTnt || x instanceof FallingBlockEntity || x instanceof net.minecraft.world.entity.monster.Creeper c && c.isIgnited()).isEmpty();
        // a fire that nothing falls from yet is no end
        if (busy || lit > 0 && scene.parts().startsWith("fire")) quiet = 0;
        if (tick >= scene.least() && quiet >= QUIET && stage.later.isEmpty()) end();
        else if (tick >= scene.most()) {
            // a fire may burn on for an hour; what falls has to come down
            if (busy || !stage.later.isEmpty()) failed = "still under way after " + tick + " ticks";
            end();
        }
    }

    /** Grass that comes and goes by the game's own chance is the same ground. */
    private static boolean changed(int a, int b) {
        if (a == b) return false;
        Block was = Land.state(a).getBlock(), is = Land.state(b).getBlock();
        return was != is && !((was == Blocks.GRASS_BLOCK || was == Blocks.DIRT) && (is == Blocks.GRASS_BLOCK || is == Blocks.DIRT));
    }

    private boolean changedAt(BlockPos p) {
        int i = before.at(p);
        return changed(before.ids[i], last.ids[i]);
    }

    private void cut(MinecraftServer server, boolean kill) throws IOException {
        try (var out = new DataOutputStream(new java.io.BufferedOutputStream(Files.newOutputStream(kept())))) {
            for (int id : before.ids) out.writeInt(id);
            out.writeInt(lostBy[tick - 1]);
            out.writeInt(lit);
            out.writeInt(stage.zones.size());
            for (Stage.Zone z : stage.zones) {
                out.writeUTF(z.name());
                out.writeInt(z.blocks().size());
                for (BlockPos p : z.blocks()) out.writeLong(p.asLong());
            }
            out.writeInt(stage.counted.size());
            for (var c : stage.counted.entrySet()) {
                out.writeUTF(c.getKey());
                out.writeInt(BuiltInRegistries.ITEM.getId(c.getValue()));
            }
        }
        if (kill) {
            server.saveEverything(true, true, true);
            stage.later.put(tick + 6, () -> Runtime.getRuntime().halt(9));
        } else {
            server.halt(false);
            scene = null;
        }
    }

    private void end() {
        if (pass >= 0) write(told(), scene.id());
        if (stage.l != null && before != null) {
            Fires.out(stage.l.getServer());
            stage.after.forEach(Runnable::run);
            stage.l.getEntitiesOfClass(Entity.class, box().inflate(40), x -> !(x instanceof Player)).forEach(Entity::discard);
        }
        force(false);
        MinecraftServer server = stage.l.getServer();
        before = last = seen = null;
        begin(server);
    }

    private static void count(Map<String, Integer> m, int id) {
        m.merge(BuiltInRegistries.BLOCK.getKey(Land.state(id).getBlock()).toString().replace("minecraft:", ""), 1, Integer::sum);
    }

    private static JsonObject top(Map<String, Integer> m) {
        JsonObject o = new JsonObject();
        m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(12).forEach(e -> o.addProperty(e.getKey(), e.getValue()));
        return o;
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.;
    }

    private JsonObject told() {
        JsonObject o = new JsonObject();
        o.addProperty("parts", scene.parts());
        o.addProperty("quick", scene.quick());
        o.addProperty("run", pass);
        if (failed == null && !acted) failed = "nothing was done to it";
        if (failed == null && crowded) failed = "the scene before was still being worked";
        if (failed != null) o.addProperty("failed", failed);
        if (!acted || before == null) return o;
        last.read(stage.l);
        // what is gone, and what lies where nothing was
        Map<String, Integer> gone = new TreeMap<>(), laid = new TreeMap<>();
        int lost = 0, all = 0, fell = 0;
        for (int i = 0; i < before.ids.length; i++) {
            int a = before.ids[i], b = last.ids[i];
            if (Land.matter(a)) {
                all++;
                if (a != b && changed(a, b) && !stage.taken.contains(before.pos(i))) {
                    lost++;
                    count(gone, a);
                }
            }
            if (a != b && Land.matter(b) && (!Land.matter(a) || changed(a, b))) {
                fell++;
                count(laid, b);
            }
        }
        o.addProperty("blocks", all);
        o.addProperty("lost", lost);
        o.addProperty("laid", fell);
        o.add("gone", top(gone));
        o.add("lies", top(laid));
        JsonObject zones = new JsonObject();
        for (Stage.Zone z : stage.zones) {
            int of = 0, n = 0;
            for (BlockPos p : z.blocks()) {
                int i = before.at(p);
                if (i < 0) throw new IllegalStateException("zone " + z.name() + " lies outside the box");
                if (stage.taken.contains(p)) continue;
                of++;
                if (changed(before.ids[i], last.ids[i])) n++;
            }
            zones.addProperty(z.name(), round(of == 0 ? 0 : 100. * n / of));
        }
        o.add("zones", zones);
        BitSet hangs = last.hanging(hung);
        int hanging = 0;
        JsonArray where = new JsonArray();
        for (int i = hangs.nextSetBit(0); i >= 0; i = hangs.nextSetBit(i + 1)) {
            if (hanging++ < 5) where.add(last.pos(i).subtract(stage.o).toShortString() + " " + BuiltInRegistries.BLOCK.getKey(Land.state(last.ids[i]).getBlock()).getPath());
        }
        o.addProperty("hangs", hanging);
        o.add("hangs at", where);
        o.addProperty("lit", most);
        o.addProperty("burns", lit);
        JsonObject bodies = new JsonObject();
        for (Stage.Body b : stage.bodies) bodies.addProperty(b.name(), round(b.who().isAlive() ? b.health() - b.who().getHealth() : b.health()));
        o.add("harm", bodies);
        o.addProperty("items", stage.l.getEntitiesOfClass(ItemEntity.class, box().inflate(40)).stream().mapToInt(x -> x.getItem().getCount()).sum());
        o.addProperty("grains", pieces);
        o.addProperty("bursts", bursts);
        o.addProperty("not taken", stayed);
        stage.counted.forEach((k, v) -> o.addProperty(k, stage.count(v, box().inflate(40))));
        stage.asked.forEach((k, v) -> o.addProperty(k, round(v.getAsDouble())));
        // when: ticks after the cause
        int first = 0, half = 0, full = 0;
        int end = lostBy[tick];
        for (int t = 1; t <= tick; t++) {
            if (first == 0 && lostBy[t] > 0) first = t;
            if (half == 0 && end > 0 && 2 * lostBy[t] >= end) half = t;
            if (full == 0 && end > 0 && 20 * lostBy[t] >= 19 * end) full = t;
        }
        o.addProperty("first", first);
        o.addProperty("half", half);
        o.addProperty("most of it", full);
        o.addProperty("still at", tick - quiet);
        double[] t = Arrays.copyOfRange(ms, 1, tick + 1);
        double sum = Arrays.stream(t).sum();
        int worst = 0;
        for (int i = 0; i < t.length; i++) if (t[i] > t[worst]) worst = i;
        o.addProperty("longest tick", round(t[worst]));
        o.addProperty("longest at", worst + 1);
        Arrays.sort(t);
        o.addProperty("tick 95", round(t[(int) (t.length * .95)]));
        o.addProperty("ticks over 50", (int) Arrays.stream(t).filter(x -> x > 50).count());
        o.addProperty("rest tick", round(rest));
        // at rest: before the cause or after the last of it, whichever was the quieter; before it the ground may still be lit and sent
        int ends = tick / 10, tail = QUIET / 10;
        double calm = rest, calmWork = restWork;
        if (quiet >= QUIET && tick > 2 * QUIET) {
            calm = Math.min(calm, Arrays.stream(ms, tick - QUIET + 1, tick + 1).average().orElse(calm));
            calmWork = Math.min(calmWork, (works[ends] - works[ends - tail]) / (10 * tail));
        }
        o.addProperty("server ms", round(Math.max(0, sum - calm * t.length)));
        o.addProperty("work ms", round(Math.max(0, works[ends] - calmWork * 10 * ends)));
        return o;
    }

    private static void write(JsonObject o, String id) {
        o.addProperty("scene", id);
        try {
            Files.writeString(OUT, o + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
