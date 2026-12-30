package ua.zentix.incoming.nuclear.world;

import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.ProtoChunkTicks;
import net.neoforged.neoforge.network.PacketDistributor;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.WaveFalls;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.sandbox.Command;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.sandbox.SandboxPart;

/**
 * One street from the eye to the horizon and a missile at its end: {@code street <chunks> [rows] [wide] [floors of towers]} builds a new one, {@code streetlaunch <kt> <blocks>} sends the missile, {@code streetnext} is
 * the effect of its burst,
 * {@code birches [chunks]} a birch wood instead, {@code falls keep|now|info|reload|all|far|blue|glass|late|claim|walls|whole|sheer <n>|city|shake} ({@code blue}: stained windows in the streets built from now on; {@code glass}: four kinds of them, house by house), {@code fallsplay <s> [pace]}: the pieces again from this second after the burst, 0 stands still.
 */
@SandboxPart.Here
final class StreetPart implements SandboxPart {
    private static ChunkPos eye = new ChunkPos(2000, 0);
    /** Every third house is so many floors higher, about. */
    private static int towers;
    /** A birch wood in the place of the street, with one clearing for the eye. */
    private static boolean birches;

    @Override public String name() { return "street"; }
    @Override public Set<String> effects() { return Set.of("fallsplay", "streetburst", "streetnext"); }
    @Override public Set<String> actions() { return Set.of("street", "birches", "streetlaunch", "falls", "wave"); }
    @Override public void check(Command c) { c.need(0, 4); }

    private static final BlockState[] WALLS = {Blocks.BRICKS.defaultBlockState(), Blocks.WHITE_TERRACOTTA.defaultBlockState(), Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(),
            Blocks.YELLOW_TERRACOTTA.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.BROWN_TERRACOTTA.defaultBlockState()};
    private static final BlockState[] TRIM = {Blocks.SMOOTH_STONE.defaultBlockState(), Blocks.QUARTZ_BLOCK.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState()};

    private static void set(LevelChunk chunk, int x, int y, int z, BlockState st) {
        chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, st, false);
    }

    /** {@code row}: chunks from the street's own; 0 is the street. */
    private static LevelChunk chunk(ServerLevel level, ChunkPos pos, int row, int from, int wide, boolean houses) {
        LevelChunk chunk = new LevelChunk(level, pos);
        int g = 64;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int y = level.getMinBuildHeight(); y < g - 3; y++) set(chunk, x, y, z, Blocks.STONE.defaultBlockState());
            for (int y = g - 3; y < g; y++) set(chunk, x, y, z, Blocks.DIRT.defaultBlockState());
            BlockState top = Blocks.GRASS_BLOCK.defaultBlockState();
            int in = x + 16 * from, left = -16 * wide, right = 16 * wide + 15;
            if (houses && row == 0) top = in < left + 5 || in > right - 5 ? Blocks.SMOOTH_STONE.defaultBlockState() : (in - 7) % 8 == 0 && z % 6 < 3 ? Blocks.WHITE_CONCRETE.defaultBlockState() : Blocks.GRAY_CONCRETE.defaultBlockState();
            set(chunk, x, g, z, top);
        }
        if (houses && row == 0 && wide > 0 && Math.abs(from) == wide && Math.floorMod(pos.z, 2) == 0) {
            int tx = from > 0 ? 12 : 3;
            for (int y = g + 1; y < g + 6; y++) set(chunk, tx, y, 8, Blocks.OAK_LOG.defaultBlockState());
            for (int y = g + 4; y < g + 8; y++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                int far = Math.abs(dx) + Math.abs(dz), out = y < g + 6 ? 3 : y == g + 6 ? 2 : 1;
                if (far <= out && !(far == 0 && y < g + 6)) set(chunk, tx + dx, y, 8 + dz, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
            }
        }
        if (birches && Math.abs(from) + Math.abs(pos.z) > 0) birches(chunk, g, new java.util.Random(pos.toLong() * 7919));
        kind = Math.floorMod(pos.z, 4);
        if (houses && row != 0) house(chunk, g, row, new java.util.Random(pos.toLong() * 7919));
        Heightmap.primeHeightmaps(chunk, Set.of(RuinPlan.HEIGHTMAP_TYPES));
        return chunk;
    }

    /** Birches as close as in a birch forest, each at a place and of a height its cell of the grid gives it; a trunk stands off its chunk's edge, so that no crown is cut. */
    private static void birches(LevelChunk chunk, int g, java.util.Random r) {
        BlockState leaf = Blocks.BIRCH_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
        for (int cx = 0; cx < 3; cx++) for (int cz = 0; cz < 3; cz++) {
            if (r.nextInt(5) == 0) continue;
            int x = 2 + cx * 5 + r.nextInt(2), z = 2 + cz * 5 + r.nextInt(2), high = 5 + r.nextInt(3), top = g + high;
            for (int y = top - 2; y <= top + 1; y++) {
                int wide = y < top ? 2 : 1;
                for (int dx = -wide; dx <= wide; dx++) for (int dz = -wide; dz <= wide; dz++) {
                    int px = x + dx, pz = z + dz;
                    if (px < 0 || pz < 0 || px > 15 || pz > 15 || Math.abs(dx) == wide && Math.abs(dz) == wide && (y > top || r.nextBoolean())) continue;
                    set(chunk, px, y, pz, leaf);
                }
            }
            set(chunk, x, g, z, Blocks.DIRT.defaultBlockState());
            for (int y = g + 1; y <= top; y++) set(chunk, x, y, z, Blocks.BIRCH_LOG.defaultBlockState());
        }
    }

    private static void house(LevelChunk chunk, int g, int row, java.util.Random r) {
        int x0 = row == -1 ? 1 : 0, x1 = row == 1 ? 14 : 15, z0 = r.nextInt(4) == 0 ? 2 : 0, z1 = 15, floors = 3 + r.nextInt(5) + (r.nextInt(6) == 0 ? 4 : 0) + (towers > 0 && r.nextInt(3) == 0 ? towers / 2 + r.nextInt(towers) : 0), high = 4, top = g + floors * high;
        if (Math.abs(row) == 1) { x0 = row == 1 ? 0 : 2; x1 = row == 1 ? 13 : 15; }
        BlockState wall = WALLS[r.nextInt(WALLS.length)], trim = TRIM[r.nextInt(TRIM.length)], floor = r.nextBoolean() ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState();
        boolean gable = r.nextInt(3) != 0;
        for (int y = g + 1; y <= top; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1;
            int h = (y - g) % high;
            BlockState s = null;
            if (h == 0) s = ex || ez ? trim : floor;
            else if (ex || ez) {
                int along = ex ? z : x;
                boolean corner = ex && ez;
                s = wall;
                if (!corner && h != 1 && along % 4 >= 2) s = pane(ex);
                if (!corner && y == g + 1 && ex && along % 8 == 6) s = null;
            } else if (z == (z0 + z1) / 2 && x % 5 != 2 || x == (x0 + x1) / 2 && z % 6 != 2) s = Blocks.WHITE_TERRACOTTA.defaultBlockState();
            if (s != null) set(chunk, x, y, z, s);
        }
        if (gable) {
            BlockState tile = (r.nextBoolean() ? Blocks.BRICK_STAIRS : Blocks.DEEPSLATE_TILE_STAIRS).defaultBlockState(), ridge = tile.is(Blocks.BRICK_STAIRS) ? Blocks.BRICKS.defaultBlockState() : Blocks.DEEPSLATE_TILES.defaultBlockState();
            for (int n = 0; x0 + n <= x1 - n; n++) for (int z = z0; z <= z1; z++) {
                int y = top + 1 + n;
                boolean last = x0 + n + 1 > x1 - n - 1;
                set(chunk, x0 + n, y, z, last ? ridge : tile.setValue(StairBlock.FACING, net.minecraft.core.Direction.EAST));
                set(chunk, x1 - n, y, z, last ? ridge : tile.setValue(StairBlock.FACING, net.minecraft.core.Direction.WEST));
                if (z == z0 || z == z1) for (int x = x0 + n + 1; x < x1 - n; x++) set(chunk, x, y, z, wall);
            }
        } else {
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (x == x0 || x == x1 || z == z0 || z == z1) set(chunk, x, top + 1, z, trim);
        }
    }

    private static boolean blue, mixed;

    /** {@code falls late}: a chunk as it stood, and some blocks of its walls. */
    private record Stood(net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket whole, java.util.Map<BlockPos, BlockState> walls) {}

    private static final java.util.Map<ChunkPos, Stood> LATE = new java.util.concurrent.ConcurrentHashMap<>();
    private static boolean listens, forget, claims, claim;
    private static final java.util.Map<BlockPos, BlockState> STOOD = new java.util.concurrent.ConcurrentHashMap<>();
    /** {@code falls late slow}: ticks since the first of them was given, −1: not wanted; most houses that stood again in one tick. */
    private static int slow = -1, stood;
    private static int look;
    private static final Set<ChunkPos> SAID = new java.util.HashSet<>();
    /** Chunks given to the client after their blow, those in which walls that were gone stand again; the same of single blocks. */
    private static int given, back, blocks, hang;

    /**
     * Every tick between the blow and the ruins half of the chunks come from the server once more (it sends in order, so not after the ruins themselves) with their houses, and of the others some blocks of the walls: the worst order there can be.
     * What stands then is asked of the blocks the client draws from.
     */
    private static void late(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (LATE.isEmpty() || mc.level == null || mc.getConnection() == null) return;
        int was = given + blocks;
        // once it is to be looked at nothing more is sent
        if (look == 0 && slow < 20) for (var a : ua.zentix.incoming.client.nuclear.ClientNuclear.detonations()) for (var one : LATE.entrySet()) {
            ChunkPos at = one.getKey();
            double left = ScarQueue.due(a.d, at) - a.d.gameTime() - a.airTicks(1);
            var walls = one.getValue().walls;
            if (left < .5 || left > 4.5 || walls.isEmpty() || ua.zentix.incoming.client.RuinsAhead.delivered(at.x, at.z) || mc.level.getChunkSource().getChunk(at.x, at.z, false) == null) continue;
            if (Math.floorMod(at.z, 2) == 0) {
                // what the ruins keep of a wall stands before and after
                var down = walls.entrySet().stream().filter(w -> mc.level.getBlockState(w.getKey()) != w.getValue()).toList();
                mc.getConnection().handleLevelChunkWithLight(one.getValue().whole);
                given++;
                SAID.add(at);
                if (down.stream().anyMatch(w -> mc.level.getBlockState(w.getKey()) == w.getValue())) back++;
            } else for (var w : walls.entrySet()) {
                if (mc.level.getBlockState(w.getKey()) == w.getValue()) continue;
                mc.level.setServerVerifiedBlockState(w.getKey(), w.getValue(), 19);
                blocks++;
                if (mc.level.getBlockState(w.getKey()) == w.getValue()) hang++;
            }
        }
        if (slow >= 0 && given > 0) {
            // the ruins are kept on the server as by a slow line, far longer than they take as a rule
            int now = 0;
            for (ChunkPos at : SAID) {
                var walls = LATE.get(at).walls;
                if (walls.entrySet().stream().filter(w -> mc.level.getBlockState(w.getKey()) == w.getValue()).count() * 2 > walls.size()) now++;
            }
            if (slow >= 40) stood = Math.max(stood, now);
            if (++slow % 60 == 0) Incoming.LOG.info("STREET late: {} ticks without the ruins, of {} houses given after the blow {} stand, {} at most", slow, SAID.size(), now, stood);
            if (slow == 240) ua.zentix.incoming.work.ChunkDelivery.perTick(ua.zentix.incoming.work.ChunkDelivery.PER_TICK);
            if (slow == 360) {
                slow = -1;
                LATE.clear();
            }
            return;
        }
        if (forget && given >= 8) {
            forget = false;
            // of every hidden chunk the server takes one block away, unseen, and the renderer begins anew
            for (ChunkPos at : SAID) mc.level.setServerVerifiedBlockState(LATE.get(at).walls.keySet().iterator().next(), Blocks.AIR.defaultBlockState(), 19);
            mc.levelRenderer.allChanged();
            look = 3;
        } else if (look > 0 && --look == 0) {
            for (var one : LATE.entrySet()) {
                var walls = one.getValue().walls;
                if (Math.floorMod(one.getKey().z, 2) != 0 || !SAID.contains(one.getKey())) continue;
                Incoming.LOG.info("STREET late: forgotten, chunk {}: of {} blocks of its walls {} stand, one was taken away", one.getKey(), walls.size(), walls.entrySet().stream().filter(w -> mc.level.getBlockState(w.getKey()) == w.getValue()).count());
            }
            LATE.clear();
        }
        if (given + blocks != was) Incoming.LOG.info("STREET late: chunks given after the blow {}, houses stand again in {}; blocks given {}, hang there {}", given, back, blocks, hang);
    }

    /** Of the house being built: thin panes, stained blocks, plain blocks, stained panes. */
    private static int kind;

    private static BlockState pane(boolean alongZ) {
        if (blue || mixed && kind == 1) return Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
        if (mixed && kind == 2) return Blocks.GLASS.defaultBlockState();
        BlockState s = (mixed && kind == 3 ? Blocks.LIGHT_BLUE_STAINED_GLASS_PANE : Blocks.GLASS_PANE).defaultBlockState();
        return alongZ ? s.setValue(IronBarsBlock.NORTH, true).setValue(IronBarsBlock.SOUTH, true) : s.setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true);
    }

    /** The effect begins when the missile sent before goes off. */
    private static void next(Sandbox box) {
        var known = new java.util.HashSet<Integer>();
        for (var a : ua.zentix.incoming.client.nuclear.ClientNuclear.detonations()) known.add(a.d.id());
        box.await(() -> {
            for (var a : ua.zentix.incoming.client.nuclear.ClientNuclear.detonations()) if (!known.contains(a.d.id())) {
                box.begin(box.tick() - (int) Math.round(a.airTicks(1)));
                return;
            }
        });
    }

    @Override
    public void run(Command c, Sandbox box) {
        switch (c.verb()) {
            case "street", "birches" -> {
                birches = c.verb().equals("birches");
                int n = (int) c.number(0, 70), rows = (int) c.number(1, 2), wide = (int) c.number(2, 1);
                towers = (int) c.number(3, 0);
                eye = new ChunkPos(eye.x + 400, 0);
                ChunkPos at = eye;
                box.onServer(server -> {
                    ServerLevel level = server.overworld();
                    var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
                    for (int z = -n - 12; z <= 16; z++) for (int x = -18; x <= 18; x++) {
                        ChunkPos pos = new ChunkPos(at.x + x, z);
                        boolean houses = !birches && Math.abs(x) <= rows + wide && z >= -n && z <= 3;
                        int row = Math.abs(x) <= wide ? 0 : x - Integer.signum(x) * wide;
                        LevelChunk chunk = chunk(level, pos, row, x, wide, houses);
                        ua.zentix.incoming.util.RegionFiles.write(level, pos, ChunkSerializer.write(level, chunk));
                        // the far picture learns of it as from a server that shares it
                        var copy = new ProtoChunk(pos, UpgradeData.EMPTY, chunk.getSections(), new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), level, biomes, null);
                        var packet = new S2C.VoxyChunk(level.dimension().location(), pos.x, pos.z, LodSections.ofCopy(copy, true));
                        for (ServerPlayer p : level.players()) PacketDistributor.sendToPlayer(p, packet);
                    }
                    if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
                    Incoming.LOG.info("STREET written at chunk {}", at);
                    Sandbox.console(server, "tp @a " + (at.getMinBlockX() + 9.5) + " 65 " + at.getMiddleBlockZ() + " 180 -4");
                });
            }
            case "wave" -> ua.zentix.incoming.IncomingConfig.SERVER.nukeWaveSpeed.set(c.number(0, .35));
            case "streetlaunch" -> {
                double kt = c.number(0, 15), far = c.number(1, 1000);
                int flight = (int) c.number(2, 90) * 20;
                ChunkPos at = eye;
                box.onServer(server -> Incoming.LOG.info("STREET launched {}", NuclearStrikes.launch(server.overworld(), new Vec3(at.getMiddleBlockX(), 65, at.getMiddleBlockZ() - far), false, kt, false, null, null, flight, 0, null)));
            }
            case "streetnext" -> {
                // the missile of a streetlaunch flies at full speed; armed near its end, only the burst is slowed for the frames
                ua.zentix.incoming.client.nuclear.ClientNuclear.filmed = true;
                next(box);
            }
            case "streetburst" -> {
                double kt = c.number(0, 15), far = c.number(1, 1000);
                int flight = (int) c.number(2, 60) * 20;
                ChunkPos at = eye;
                WaveFalls.labClock = null;
                ua.zentix.incoming.client.nuclear.ClientNuclear.filmed = true;
                box.onServer(server -> { if (flight == 0) NuclearStrikes.detonateNow(server.overworld(), new Vec3(at.getMiddleBlockX(), 65, at.getMiddleBlockZ() - far), kt, false, null, null); else NuclearStrikes.launch(server.overworld(), new Vec3(at.getMiddleBlockX(), 65, at.getMiddleBlockZ() - far), false, kt, false, null, null, flight, 0, null); });
                next(box);
            }
            case "falls" -> {
                switch (c.args().isEmpty() ? "info" : c.args().getFirst()) {
                    case "keep" -> WaveFalls.keep = true;
                    // near houses as the far renderer shows them: from the next strike on
                    case "late" -> {
                        if (!listens) net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(StreetPart::late);
                        listens = true;
                        LATE.clear();
                        SAID.clear();
                        STOOD.clear();
                        // falls late forget: the renderer begins anew in the middle; the ruins are still to come, so the houses must not stand again
                        forget = c.args().contains("forget");
                        slow = c.args().contains("slow") ? 0 : -1;
                        stood = 0;
                        ua.zentix.incoming.work.ChunkDelivery.perTick(slow == 0 ? 0 : ua.zentix.incoming.work.ChunkDelivery.PER_TICK);
                        given = back = blocks = hang = 0;
                        ChunkPos at = eye;
                        box.onServer(server -> {
                            ServerLevel level = server.overworld();
                            for (int z = -24; z <= 3; z++) for (int x = -4; x <= 4; x++) {
                                LevelChunk chunk = level.getChunkSource().getChunkNow(at.x + x, z);
                                if (chunk == null) continue;
                                var walls = new java.util.HashMap<BlockPos, BlockState>();
                                for (int i = 0; i < 256; i += 3) for (int y = 70; y < 86; y += 5) {
                                    BlockPos p = new BlockPos(chunk.getPos().getBlockX(i & 15), y, chunk.getPos().getBlockZ(i >> 4));
                                    if (chunk.getBlockState(p).isSolidRender(level, p)) walls.put(p, chunk.getBlockState(p));
                                }
                                STOOD.putAll(walls);
                                if (!c.args().contains("watch")) LATE.put(chunk.getPos(), new Stood(new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null), walls));
                            }
                            Incoming.LOG.info("STREET late: {} chunks remembered", LATE.size());
                        });
                    }
                    // all land is somebody's, and no strike may change it: every house must stand again on the client's screen too
                    case "claim" -> {
                        if (!claims) net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ExplosionEvent.Detonate e) -> { if (claim) e.getAffectedBlocks().clear(); });
                        claims = true;
                        claim ^= true;
                    }
                    // of the blocks of walls remembered by "late", how many stand
                    case "walls" -> {
                        var mc = Minecraft.getInstance();
                        int all = 0, up = 0;
                        for (var one : STOOD.entrySet()) {
                            all++;
                            if (mc.level.getBlockState(one.getKey()) == one.getValue()) up++;
                        }
                        int shown = up, of = all;
                        mc.getSingleplayerServer().execute(() -> {
                            ServerLevel level = mc.getSingleplayerServer().overworld();
                            long there = STOOD.entrySet().stream().filter(w -> level.getBlockState(w.getKey()) == w.getValue()).count();
                            Incoming.LOG.info("STREET walls: {} of {} blocks stand, on the server {}", shown, of, there);
                        });
                    }
                    // of the chunks whose pieces have flown since it was asked first, in how many a house was still seen: none, wherever the player went meanwhile
                    case "whole" -> {
                        if (WaveFalls.watched == null) WaveFalls.watched = new int[2];
                        Incoming.LOG.info("STREET whole: {} of {} chunks after their blow", WaveFalls.watched[1], WaveFalls.watched[0]);
                    }
                    case "blue" -> blue ^= true;
                    case "glass" -> mixed ^= true;
                    // so many faces one sees through may be drawn: what goes first
                    case "sheer" -> ua.zentix.destruction.client.sweep.Sweep.sheer = Math.min(100_000, Integer.parseInt(c.args().get(1)));
                    case "far" -> WaveFalls.labFar ^= true;
                    case "now" -> WaveFalls.labClock = null;
                    case "change" -> WaveFalls.changeAll();
                    case "drop" -> WaveFalls.keep = false;
                    // what Voxy holds along a row of houses: chunk, height of the roof
                    case "voxy" -> {
                        var mc = Minecraft.getInstance();
                        Object voxy = ua.zentix.incoming.client.map.VoxyCells.engine(mc.level);
                        ChunkPos at = eye;
                        Thread.ofPlatform().start(() -> {
                            var cells = ua.zentix.incoming.client.map.VoxyCells.of(voxy, 0);
                            StringBuilder b = new StringBuilder();
                            for (int z = 0; z > -276; z -= 6) {
                                int most = 0;
                                for (int x = -80; x < 80; x += 5) {
                                    int y = 120;
                                    while (y > most && cells.state((at.x << 4) + x, y, z << 4 | 8).isAir()) y--;
                                    most = Math.max(most, y);
                                }
                                b.append(z).append(':').append(most).append(' ');
                            }
                            Incoming.LOG.info("STREET voxy {}", b);
                        });
                    }
                    // with what stands behind other things, or without again
                    case "all" -> ua.zentix.destruction.client.sweep.Sweep.all ^= true;
                    // every third chunk leaves the card, and the others move together
                    case "shake" -> ua.zentix.destruction.client.sweep.Sweep.shake();
                    case "city" -> {
                        if (c.args().size() > 1 && c.args().get(1).equals("off")) CityCount.off();
                        else Thread.ofPlatform().start(() -> CityCount.run(c.number(1, 1), c.number(2, 450)));
                    }
                    case "reload" -> WaveFalls.sweeps().forEach(s -> s.anew = true);
                    default -> WaveFalls.sweeps().forEach(s -> Incoming.LOG.info("STREET {}; drawn {}, one sees through {}; {}", s, s.drawn(), s.clear(), s.hidden()));
                }
            }
            default -> {
                double from = c.number(0, 0), pace = c.number(1, 1);
                WaveFalls.sweeps().forEach(s -> s.anew = true);
                WaveFalls.labClock = () -> from + pace * Math.max(0, box.age(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true)));
                box.begin();
            }
        }
    }
}
