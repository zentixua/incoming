package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.shorts.ShortOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundChunksBiomesPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LightEngine;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.far.GroundChanges;
import ua.zentix.incoming.client.nuclear.FlashMarksClient;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.FlashbackReplay;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.world.RuinPlan;
import ua.zentix.incoming.nuclear.world.ScorchedBiomes;
import ua.zentix.matter.blocks.ClientGas;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Land a flash has burnt, chunk by chunk as the server tells it ({@link S2C.FlashBurnt}): hundreds of chunks within a few ticks, each with some dozens of blocks that are only another turf or a plant
 * less. Those go straight into the sections, which are made where the packet is read ({@link BurntChunk}) and only put in here; what gives or stops light, or has an entity of its own, goes the game's way. Every section is marked once a frame, whatever burnt in it and beside it
 * ({@link #draw}). Render thread.
 */
final class FlashBurn {
    private FlashBurn() {}

    /** Sections to be drawn anew, and chunks whose ground has other colours, since the last frame. */
    private static final LongOpenHashSet DRAWN = new LongOpenHashSet(), COLOURED = new LongOpenHashSet();
    /** Sections that have burnt as foreseen: they are built already ({@link BurntAhead}); by the strike. */
    private static final Long2IntOpenHashMap EXPECTED = new Long2IntOpenHashMap();
    /** Weakly: nothing tells of a world that was left, and held here it stayed in memory with all its chunks. */
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    /** What the player changes by hand is not known to the server yet: so near blocks are set the game's way, which keeps account of it. */
    private static final double REACH = 8;
    /** For the log: chunks, blocks put straight into their sections, blocks set the game's way, sections marked, and sections that waited for the blow. */
    static int chunks, straight, slowly, lit, marked, waited;

    /** Chunks put in as they were made where the packet was read, blocks changed between the two, chunks the blow had taken burnt already, chunks written block by block at once, and coloured at once. */
    private static int ready, since, fallen, atOnce, anew;

    /** On the network's thread: all that can be known of the burnt chunk is made here, for hundreds of them come in the frames of the burst. */
    static Runnable receive(S2C.FlashBurnt p) {
        // a recording takes the game's packets as they are read: written later, the burnt land came after the ruins of the same chunk
        ClientLevel into = Minecraft.getInstance().level;
        if (into != null && !Replay.active()) FlashbackReplay.also(() -> recorded(into, p));
        var marks = FlashMarksClient.receive(new S2C.NukeFlashMarks(p.chunk(), p.marks()));
        BurntChunk made = into == null || Replay.active() ? null : made(into, p);
        return () -> apply(p, made, marks);
    }

    /** Null: not here yet, or being written into just now; then it is done at once. */
    @Nullable
    private static BurntChunk made(ClientLevel level, S2C.FlashBurnt p) {
        try {
            LevelChunk chunk = level.getChunkSource().getChunk(ChunkPos.getX(p.chunk()), ChunkPos.getZ(p.chunk()), false);
            if (chunk == null) return null;
            BurntChunk ahead = BurntAhead.ready(p);
            return ahead != null && ahead.of(chunk) && ahead.fits(chunk.getSections()) ? ahead : BurntChunk.of(chunk, p, level.registryAccess().registryOrThrow(Registries.BIOME));
        } catch (RuntimeException e) {
            // the render thread gave a palette another entry while it was copied
            Incoming.LOG.debug("Burnt chunk {} is not made ahead", new ChunkPos(p.chunk()), e);
            return null;
        }
    }

    private static void apply(S2C.FlashBurnt p, @Nullable BurntChunk made, FlashMarksClient.Received marks) {
        ClientLevel level = Minecraft.getInstance().level;
        int x = ChunkPos.getX(p.chunk()), z = ChunkPos.getZ(p.chunk());
        LevelChunk chunk = level == null ? null : level.getChunkSource().getChunk(x, z, false);
        // a replay's own server has the blocks and colours from the game's packets beside this one ({@link #recorded})
        if (chunk == null || Replay.active()) {
            marks.run();
            return;
        }
        begin(level);
        chunks++;
        int[] masks = new int[chunk.getSectionsCount()];
        if (made != null && !made.of(chunk)) made = null;
        // the client has taken its houses down by itself: what pieces took does not come back
        boolean ours = RuinsAhead.ours(x, z);
        RuinsAhead.Stays stays = ours ? RuinsAhead.stays(x, z) : null;
        // what the player may be changing by hand, and what is written down for the server's answer, is decided block by block
        int[] rest = stays == null ? null : rest(chunk, p, stays);
        if (rest != null && rest.length * 4 <= p.cells().length) {
            // the blow took it burnt already, from what was made in flight
            fallen++;
            blocks(level, chunk, p, rest, masks);
        } else if (made != null && (!ours || stays != null) && !near(chunk.getPos())) {
            ready++;
            put(level, chunk, p, made, stays, masks);
        } else {
            atOnce++;
            blocks(level, chunk, p, p.cells(), masks);
        }
        if (stays != null) heights(chunk, p);
        BurntChunk.Colour colour = made == null ? BurntChunk.Colour.ANEW : made.colour(chunk.getSections());
        if (colour == BurntChunk.Colour.ANEW && p.levels().length > 0) {
            anew++;
            if (ScorchedBiomes.write(level.registryAccess().registryOrThrow(Registries.BIOME), chunk.getSections(), chunk.getMinSection(), new ScorchedBiomes.Cells(p.levels(), p.from())) > 0) colour = BurntChunk.Colour.DONE;
        }
        if (colour == BurntChunk.Colour.DONE) for (int i = 0; i < masks.length; i++) masks[i] |= SectionMarks.COLOURS;
        // its colours are known here only; the ruins, once here, brought theirs
        if (p.levels().length > 0 && !RuinsAhead.delivered(x, z)) FlashbackReplay.also(() -> List.of(ClientboundChunksBiomesPacket.forChunks(List.of(chunk))));
        VoxyIngest.changed(chunk, masks);
        // what was foreseen in flight is built already, and so are the ruins of it
        int[] off = BurntAhead.arrived(chunk, p.marks(), masks, EXPECTED);
        if (off == null) off = masks;
        if (BurntAhead.any(off)) RuinsAhead.burnt(chunk, off);
        for (int m : off) if ((m & SectionMarks.COLOURS) != 0) {
            COLOURED.add(p.chunk());
            break;
        }
        sections(chunk.getPos(), chunk.getMinSection(), off, DRAWN);
        marks.run(off == masks ? (sx, sy, sz) -> DRAWN.add(SectionPos.asLong(sx, sy, sz)) : (sx, sy, sz) -> {});
    }

    /** The sections a chunk's changes touch ({@link SectionMarks#bit}). */
    private static void sections(ChunkPos at, int lowest, int[] masks, LongOpenHashSet out) {
        for (int i = 0; i < masks.length; i++) if ((masks[i] & SectionMarks.ALL) != 0) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if ((masks[i] & SectionMarks.bit(dx, dy, dz)) != 0) out.add(SectionPos.asLong(at.x + dx, lowest + i + dy, at.z + dz));
        }
    }

    /** The sections that look another way after these changes of one chunk, by its colours too ({@link SectionMarks#COLOURS}). */
    static void reached(ClientLevel level, ChunkPos at, int lowest, int[] masks, LongOpenHashSet out) {
        sections(at, lowest, masks, out);
        for (int m : masks) if ((m & SectionMarks.COLOURS) != 0) {
            LongOpenHashSet one = new LongOpenHashSet();
            one.add(at.toLong());
            coloured(level, one, out);
            return;
        }
    }

    /** The sections with something in the colours of the ground round these chunks. */
    private static void coloured(ClientLevel level, LongOpenHashSet chunks, LongOpenHashSet out) {
        SectionMarks.Coloured coloured = new SectionMarks.Coloured(level);
        LongOpenHashSet round = new LongOpenHashSet();
        for (long c : chunks) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) round.add(ChunkPos.asLong(ChunkPos.getX(c) + dx, ChunkPos.getZ(c) + dz));
        for (long c : round) for (int y = level.getMinSection(); y < level.getMaxSection(); y++) {
            if (coloured.redrawn(ChunkPos.getX(c), y, ChunkPos.getZ(c), chunks.contains(c))) out.add(SectionPos.asLong(ChunkPos.getX(c), y, ChunkPos.getZ(c)));
        }
    }

    /** Cells of the packet in which the client's chunk is not yet as it will be. */
    private static int[] rest(LevelChunk chunk, S2C.FlashBurnt p, RuinsAhead.Stays stays) {
        it.unimi.dsi.fastutil.ints.IntArrayList out = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (int c : p.cells()) {
            int i = RuinPlan.sectionOf(c);
            if (i >= chunk.getSectionsCount() || RuinPlan.state(c) >= p.states().size()) continue;
            if (chunk.getSection(i).getBlockState(c & 15, c >> 8 & 15, c >> 4 & 15) != stays.at(i, c & 0xFFF, p.states().get(RuinPlan.state(c)))) out.add(c);
        }
        return out.toIntArray();
    }

    /** What lives by the heights of a chunk that fell burnt has not heard of it. */
    private static void heights(LevelChunk chunk, S2C.FlashBurnt p) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int c : p.cells()) if (RuinPlan.sectionOf(c) < chunk.getSectionsCount()) for (Heightmap.Types h : HEIGHTS) {
            int y = place(chunk, c, at).getY();
            chunk.getOrCreateHeightmapUnprimed(h).update(c & 15, y, c >> 4 & 15, chunk.getBlockState(at));
        }
        GroundChanges.sameHeights(chunk.getPos().x, chunk.getPos().z);
    }

    private static boolean near(ChunkPos at) {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        double dx = Math.max(Math.max(at.getMinBlockX() - player.getX(), player.getX() - at.getMaxBlockX() - 1), 0), dz = Math.max(Math.max(at.getMinBlockZ() - player.getZ(), player.getZ() - at.getMaxBlockZ() - 1), 0);
        return dx * dx + dz * dz < REACH * REACH;
    }

    /** What was made ahead takes its place in the chunk. */
    private static void put(ClientLevel level, LevelChunk chunk, S2C.FlashBurnt p, BurntChunk made, @Nullable RuinsAhead.Stays stays, int[] masks) {
        boolean[] empty = new boolean[masks.length];
        for (int i = 0; i < empty.length; i++) empty[i] = chunk.getSection(i).hasOnlyAir();
        BurntChunk.Put put = made.put(chunk.getSections(), p, stays);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < empty.length; i++) if (empty[i] != chunk.getSection(i).hasOnlyAir()) {
            level.getChunkSource().getLightEngine().updateSectionStatus(SectionPos.of(chunk.getPos(), chunk.getSectionYFromSectionIndex(i)).origin(), chunk.getSection(i).hasOnlyAir());
        }
        for (int i = 0; i < masks.length; i++) masks[i] |= put.masks()[i];
        straight += made.straight();
        lit += made.lit();
        since += put.since();
        for (int c : made.heights()) for (Heightmap.Types h : HEIGHTS) {
            int y = place(chunk, c, at).getY();
            chunk.getOrCreateHeightmapUnprimed(h).update(c & 15, y, c >> 4 & 15, chunk.getBlockState(at));
        }
        for (int c : made.surface()) ClientGas.blockChanged(level, place(chunk, c, at));
        if (made.straight() > 0) ground(chunk, made.surface().length == 0);
        if (put.left().length > 0) blocks(level, chunk, p, put.left(), masks);
    }

    private static BlockPos.MutableBlockPos place(LevelChunk chunk, int c, BlockPos.MutableBlockPos at) {
        return at.set(chunk.getPos().getBlockX(c & 15), SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(RuinPlan.sectionOf(c))) + (c >> 8 & 15), chunk.getPos().getBlockZ(c >> 4 & 15));
    }

    private static void ground(LevelChunk chunk, boolean same) {
        if (same) GroundChanges.sameHeights(chunk.getPos().x, chunk.getPos().z);
        else GroundChanges.chunk(chunk.getPos().x, chunk.getPos().z);
    }

    /** The same as the game would have sent it, for a recording: what the server says, not what the client has made of it. */
    private static List<Packet<?>> recorded(ClientLevel level, S2C.FlashBurnt p) {
        List<Packet<?>> out = new ArrayList<>();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        LevelChunkSection[] told = new LevelChunkSection[level.getSectionsCount()];
        ShortOpenHashSet[] cells = new ShortOpenHashSet[told.length];
        for (int c : p.cells()) {
            int i = RuinPlan.sectionOf(c), state = RuinPlan.state(c);
            if (i >= told.length || state >= p.states().size()) continue;
            if (told[i] == null) {
                told[i] = new LevelChunkSection(biomes);
                cells[i] = new ShortOpenHashSet();
            }
            int x = c & 15, y = c >> 8 & 15, z = c >> 4 & 15;
            told[i].setBlockState(x, y, z, p.states().get(state), false);
            cells[i].add((short) (x << 8 | z << 4 | y));
        }
        for (int i = 0; i < told.length; i++) if (told[i] != null) out.add(new ClientboundSectionBlocksUpdatePacket(SectionPos.of(new ChunkPos(p.chunk()), level.getSectionYFromSectionIndex(i)), cells[i], told[i]));
        return out;
    }

    static void begin(ClientLevel level) {
        if (level == world.get()) return;
        world = new WeakReference<>(level);
        DRAWN.clear();
        EXPECTED.clear();
        COLOURED.clear();
    }

    /** Block by block, {@code cells} of the packet. */
    private static void blocks(ClientLevel level, LevelChunk chunk, S2C.FlashBurnt p, int[] cells, int[] masks) {
        // the client has taken its houses down by itself: what pieces took does not come back
        boolean ours = RuinsAhead.ours(chunk.getPos().x, chunk.getPos().z), same = true, any = false;
        RuinsAhead.Stays stays = ours ? RuinsAhead.stays(chunk.getPos().x, chunk.getPos().z) : (i, cell, now) -> now;
        var player = Minecraft.getInstance().player;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        Heightmap[] heights = new Heightmap[HEIGHTS.length];
        for (int i = 0; i < heights.length; i++) heights[i] = chunk.getOrCreateHeightmapUnprimed(HEIGHTS[i]);
        for (int c : cells) {
            int i = RuinPlan.sectionOf(c), lx = c & 15, ly = c >> 8 & 15, lz = c >> 4 & 15;
            if (i >= masks.length || RuinPlan.state(c) >= p.states().size()) continue;
            LevelChunkSection section = chunk.getSection(i);
            BlockState told = p.states().get(RuinPlan.state(c)), now = stays == null ? told : stays.at(i, c & 0xFFF, told), was = section.getBlockState(lx, ly, lz);
            place(chunk, c, at);
            boolean plain = plain(chunk, at, was, now);
            if (!plain) lit++;
            if (!plain || stays == null || player != null && player.distanceToSqr(at.getX() + .5, at.getY() + .5, at.getZ() + .5) < REACH * REACH) {
                level.setServerVerifiedBlockState(at.immutable(), told, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
                slowly++;
                continue;
            }
            if (was == now) continue;
            boolean empty = section.hasOnlyAir();
            section.setBlockState(lx, ly, lz, now, false);
            if (empty != section.hasOnlyAir()) level.getChunkSource().getLightEngine().updateSectionStatus(at, section.hasOnlyAir());
            for (Heightmap h : heights) h.update(lx, at.getY(), lz, now);
            masks[i] |= SectionMarks.around(c & 0xFFF);
            any = true;
            straight++;
            if (SectionMarks.sameSurface(was, now)) continue;
            same = false;
            ClientGas.blockChanged(level, at);
        }
        if (any) ground(chunk, same);
    }

    static final Heightmap.Types[] HEIGHTS = {Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE};

    /** Only another picture: no entity, and the same to light. */
    static boolean plain(BlockGetter chunk, BlockPos at, BlockState was, BlockState now) {
        return !was.hasBlockEntity() && !now.hasBlockEntity() && !LightEngine.hasDifferentLightProperties(chunk, at, was, now);
    }

    /** Once a frame, before the renderer asks what is to be drawn: each section once. */
    static void draw() {
        if (DRAWN.isEmpty() && COLOURED.isEmpty() && EXPECTED.isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || level != world.get()) {
            DRAWN.clear();
            EXPECTED.clear();
            COLOURED.clear();
            return;
        }
        if (!COLOURED.isEmpty() || !EXPECTED.isEmpty()) level.clearTintCaches();
        if (!COLOURED.isEmpty()) coloured(level, COLOURED, DRAWN);
        COLOURED.clear();
        var renderer = Minecraft.getInstance().levelRenderer;
        for (long s : DRAWN) {
            BurntAhead.outdated(s);
            if (waits(s)) continue;
            renderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
            marked++;
        }
        for (var e : EXPECTED.long2IntEntrySet()) {
            long s = e.getLongKey();
            if (DRAWN.contains(s)) continue;
            if (waits(s)) BurntAhead.outdated(s);
            else BurntAhead.show(s, e.getIntValue());
        }
        DRAWN.clear();
        EXPECTED.clear();
    }

    /** It is drawn with the chunk's fall, or its ruins are. */
    private static boolean waits(long s) {
        int x = SectionPos.x(s), y = SectionPos.y(s), z = SectionPos.z(s);
        if (!RuinsAhead.hold(x, y, z)) return RuinsAhead.later(x, y, z, x, y, z);
        waited++;
        return true;
    }

    static String describe() {
        return "burnt chunks " + chunks + ", made ahead " + ready + " (" + since + " blocks changed since), fallen burnt " + fallen + ", at once " + atOnce + ", coloured at once " + anew + ": blocks " + straight + " straight, " + slowly + " the game's way (" + lit + " for their light), sections marked " + marked + ", with their fall " + waited + "; " + BurntAhead.describe();
    }
}
