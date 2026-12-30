package ua.zentix.incoming.client;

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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LightEngine;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.far.GroundChanges;
import ua.zentix.incoming.client.nuclear.FlashMarksClient;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.FlashbackReplay;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.world.RuinPlan;
import ua.zentix.incoming.nuclear.world.ScorchedBiomes;
import ua.zentix.matter.blocks.ClientGas;

import java.util.ArrayList;
import java.util.List;

/**
 * Land a flash has burnt, chunk by chunk as the server tells it ({@link S2C.FlashBurnt}): hundreds of chunks within a few ticks, each with some dozens of blocks that are only another turf or a plant
 * less. Those go straight into the sections; what gives or stops light, or has an entity of its own, goes the game's way. Every section is marked once a frame, whatever burnt in it and beside it
 * ({@link #draw}). Render thread.
 */
final class FlashBurn {
    private FlashBurn() {}

    /** Sections to be drawn anew, and chunks whose ground has other colours, since the last frame. */
    private static final LongOpenHashSet DRAWN = new LongOpenHashSet(), COLOURED = new LongOpenHashSet();
    @Nullable
    private static ClientLevel world;
    /** What the player changes by hand is not known to the server yet: so near blocks are set the game's way, which keeps account of it. */
    private static final double REACH = 8;
    /** For the log: chunks, blocks put straight into their sections, blocks set the game's way, sections marked, and sections that waited for the blow. */
    static int chunks, straight, slowly, lit, marked, waited;

    /** On the network's thread. */
    static Runnable receive(S2C.FlashBurnt p) {
        // a recording takes the game's packets as they are read: written later, the burnt land came after the ruins of the same chunk
        ClientLevel into = Minecraft.getInstance().level;
        if (into != null && !Replay.active()) FlashbackReplay.also(() -> recorded(into, p));
        var marks = FlashMarksClient.receive(new S2C.NukeFlashMarks(p.chunk(), p.marks()));
        return () -> apply(p, marks);
    }

    private static void apply(S2C.FlashBurnt p, FlashMarksClient.Received marks) {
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
        blocks(level, chunk, p, masks);
        if (p.levels().length > 0 && ScorchedBiomes.write(level.registryAccess().registryOrThrow(Registries.BIOME), chunk.getSections(), chunk.getMinSection(), new ScorchedBiomes.Cells(p.levels(), p.from())) > 0) {
            COLOURED.add(p.chunk());
            for (int i = 0; i < masks.length; i++) masks[i] |= SectionMarks.COLOURS;
        }
        // its colours are known here only; the ruins, once here, brought theirs
        if (p.levels().length > 0 && !RuinsAhead.delivered(x, z)) FlashbackReplay.also(() -> List.of(ClientboundChunksBiomesPacket.forChunks(List.of(chunk))));
        RuinsAhead.burnt(chunk, masks);
        VoxyIngest.changed(chunk, masks);
        for (int i = 0; i < masks.length; i++) if ((masks[i] & SectionMarks.ALL) != 0) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if ((masks[i] & SectionMarks.bit(dx, dy, dz)) != 0) DRAWN.add(SectionPos.asLong(x + dx, chunk.getMinSection() + i + dy, z + dz));
        }
        marks.run((sx, sy, sz) -> DRAWN.add(SectionPos.asLong(sx, sy, sz)));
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

    private static void begin(ClientLevel level) {
        if (level == world) return;
        world = level;
        DRAWN.clear();
        COLOURED.clear();
    }

    private static void blocks(ClientLevel level, LevelChunk chunk, S2C.FlashBurnt p, int[] masks) {
        // the client has taken its houses down by itself: what pieces took does not come back
        boolean ours = RuinsAhead.ours(chunk.getPos().x, chunk.getPos().z), same = true, any = false;
        RuinsAhead.Stays stays = ours ? RuinsAhead.stays(chunk.getPos().x, chunk.getPos().z) : (i, cell, now) -> now;
        var player = Minecraft.getInstance().player;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        Heightmap[] heights = new Heightmap[HEIGHTS.length];
        for (int i = 0; i < heights.length; i++) heights[i] = chunk.getOrCreateHeightmapUnprimed(HEIGHTS[i]);
        for (int c : p.cells()) {
            int i = RuinPlan.sectionOf(c), lx = c & 15, ly = c >> 8 & 15, lz = c >> 4 & 15;
            if (i >= masks.length || RuinPlan.state(c) >= p.states().size()) continue;
            LevelChunkSection section = chunk.getSection(i);
            BlockState told = p.states().get(RuinPlan.state(c)), now = stays == null ? told : stays.at(i, c & 0xFFF, told), was = section.getBlockState(lx, ly, lz);
            at.set(chunk.getPos().getBlockX(lx), SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i)) + ly, chunk.getPos().getBlockZ(lz));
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
        if (!any) return;
        if (same) GroundChanges.sameHeights(chunk.getPos().x, chunk.getPos().z);
        else GroundChanges.chunk(chunk.getPos().x, chunk.getPos().z);
    }

    private static final Heightmap.Types[] HEIGHTS = {Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE};

    /** Only another picture: no entity, and the same to light. */
    private static boolean plain(LevelChunk chunk, BlockPos at, BlockState was, BlockState now) {
        return !was.hasBlockEntity() && !now.hasBlockEntity() && !LightEngine.hasDifferentLightProperties(chunk, at, was, now);
    }

    /** Once a frame, before the renderer asks what is to be drawn: each section once. */
    static void draw() {
        if (DRAWN.isEmpty() && COLOURED.isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || level != world) {
            DRAWN.clear();
            COLOURED.clear();
            return;
        }
        if (!COLOURED.isEmpty()) {
            level.clearTintCaches();
            SectionMarks.Coloured coloured = new SectionMarks.Coloured(level);
            LongOpenHashSet round = new LongOpenHashSet();
            for (long c : COLOURED) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) round.add(ChunkPos.asLong(ChunkPos.getX(c) + dx, ChunkPos.getZ(c) + dz));
            for (long c : round) for (int y = level.getMinSection(); y < level.getMaxSection(); y++) {
                if (coloured.redrawn(ChunkPos.getX(c), y, ChunkPos.getZ(c), COLOURED.contains(c))) DRAWN.add(SectionPos.asLong(ChunkPos.getX(c), y, ChunkPos.getZ(c)));
            }
            COLOURED.clear();
        }
        var renderer = Minecraft.getInstance().levelRenderer;
        for (long s : DRAWN) {
            int x = SectionPos.x(s), y = SectionPos.y(s), z = SectionPos.z(s);
            if (RuinsAhead.hold(x, y, z)) {
                waited++;
                continue;
            }
            if (RuinsAhead.later(x, y, z, x, y, z)) continue;
            renderer.setSectionDirty(x, y, z);
            marked++;
        }
        DRAWN.clear();
    }

    static String describe() {
        return "burnt chunks " + chunks + ": blocks " + straight + " straight, " + slowly + " the game's way (" + lit + " for their light), sections marked " + marked + ", with their fall " + waited;
    }
}
