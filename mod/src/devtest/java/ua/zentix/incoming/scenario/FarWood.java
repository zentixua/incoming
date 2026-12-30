package ua.zentix.incoming.scenario;

import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.ProtoChunkTicks;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.VoxyIngest;
import ua.zentix.incoming.compat.DhChunks;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.net.S2C;
import ua.zentix.sandbox.Sandbox;

/**
 * Land past the loaded chunks that Voxy or Distant Horizons alone draws: a plain, then a hill under a wood, south of the site ({@code sight … far}). The client gets it as from a server that shares its far
 * land ({@code S2C.VoxyChunk}, as {@code StreetPart} gives its street); Distant Horizons takes it by its own interface. The blocks are kept: what truly stands under the crosshair is asked of them.
 */
final class FarWood {
    /** From where to where along Z, half the width, and the hill: its middle, height and spread, blocks. */
    private static final int FROM = 160, TO = 1360, HALF = 288, MIDDLE = 1000, HIGH = 90, WIDE = 150, WOOD = 560;
    private static final int APART = 7;
    /** Ticks for the far land's mod to mesh what it took in: Distant Horizons says nothing of its queue. Chunks it is given a tick: it drops what does not fit there. */
    private static final int MESHED = VoxyIngest.available() ? 200 : 1200, A_TICK = 12;

    private final BlockPos site;
    private final Map<Long, LevelChunk> chunks = new ConcurrentHashMap<>();
    private final Queue<ProtoChunk> toDh = new ConcurrentLinkedQueue<>();
    private volatile boolean given;
    private int calm;

    FarWood(BlockPos site) {
        this.site = site;
    }

    private static int ground(int x, int z) {
        double r2 = (x * (double) x + Mth.square((double) z - MIDDLE)) / (2.0 * WIDE * WIDE);
        return Sandbox.GROUND + (int) Math.round(HIGH * Math.exp(-r2));
    }

    /** Server thread. */
    void give(ServerLevel level) {
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        int cx = site.getX() >> 4, cz = site.getZ() >> 4;
        for (int z = FROM >> 4; z <= TO >> 4; z++) for (int x = -HALF >> 4; x <= HALF >> 4; x++) {
            LevelChunk chunk = chunk(level, new ChunkPos(cx + x, cz + z));
            chunks.put(chunk.getPos().toLong(), chunk);
            var copy = new ProtoChunk(chunk.getPos(), UpgradeData.EMPTY, chunk.getSections(), new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), level, biomes, null);
            if (!VoxyIngest.available()) {
                Heightmap.primeHeightmaps(copy, chunk.getHeightmaps().stream().map(Map.Entry::getKey).collect(Collectors.toSet()));
                copy.setPersistedStatus(ChunkStatus.FULL);
                copy.setLightCorrect(true);
                toDh.add(copy);
                continue;
            }
            var packet = new S2C.VoxyChunk(level.dimension().location(), chunk.getPos().x, chunk.getPos().z, LodSections.ofCopy(copy, true));
            for (ServerPlayer p : level.players()) PacketDistributor.sendToPlayer(p, packet);
        }
        given = true;
    }

    /** Whether a mod that draws far land is here to take it. */
    static boolean possible() {
        return VoxyIngest.available() || DhChunks.available();
    }

    /** Voxy or Distant Horizons has it all and has had the time to draw it; asked once a tick. */
    boolean taken() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        for (int n = 0; n < A_TICK && !toDh.isEmpty(); n++) {
            ProtoChunk one = toDh.poll();
            server.execute(() -> overwrite(server.overworld(), one));
        }
        calm = given && toDh.isEmpty() && (!VoxyIngest.available() || waiting() == 0) ? calm + 1 : 0;
        return calm > MESHED;
    }

    private static void overwrite(ServerLevel level, ProtoChunk chunk) {
        try {
            var m = DhChunks.class.getDeclaredMethod("overwrite", ServerLevel.class, ChunkAccess.class);
            m.setAccessible(true);
            m.invoke(null, level, chunk);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int waiting() {
        try {
            var m = VoxyIngest.class.getDeclaredMethod("taskCount");
            m.setAccessible(true);
            return (int) m.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private LevelChunk chunk(ServerLevel level, ChunkPos pos) {
        LevelChunk chunk = new LevelChunk(level, pos);
        BlockState stone = Blocks.STONE.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState();
        int x0 = pos.getMinBlockX() - site.getX(), z0 = pos.getMinBlockZ() - site.getZ();
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int top = ground(x0 + x, z0 + z);
            for (int y = level.getMinBuildHeight(); y <= top; y++) set(chunk, x, y, z, y == top ? grass : y > top - 4 ? dirt : stone);
        }
        for (int gz = Math.floorDiv(z0 - 5, APART); gz * APART < z0 + 21; gz++) for (int gx = Math.floorDiv(x0 - 5, APART); gx * APART < x0 + 21; gx++) tree(chunk, gx, gz, x0, z0);
        Heightmap.primeHeightmaps(chunk, Set.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES));
        return chunk;
    }

    /** Uneven oaks with crowns that touch: the part of one that falls into the chunk. */
    private static void tree(LevelChunk chunk, int gx, int gz, int x0, int z0) {
        int h = Mth.murmurHash3Mixer(gx * 7919 + gz * 104729), tx = gx * APART + (h & 3) - 1, tz = gz * APART + (h >> 2 & 3) - 1, trunk = 5 + (h >> 4 & 3);
        if (tz < WOOD || (h >> 8 & 7) == 0) return;
        int foot = ground(tx, tz) + 1;
        BlockState log = Blocks.OAK_LOG.defaultBlockState(), leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int y = trunk - 1; y <= trunk + 2; y++) {
            int r = y > trunk ? 2 : 3;
            for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
                int x = tx + dx - x0, z = tz + dz - z0;
                if (x >= 0 && z >= 0 && x < 16 && z < 16 && foot + y > ground(tx + dx, tz + dz)) set(chunk, x, foot + y, z, leaf);
            }
        }
        if (tx < x0 || tz < z0 || tx >= x0 + 16 || tz >= z0 + 16) return;
        for (int y = 0; y < trunk + 2; y++) set(chunk, tx - x0, foot + y, tz - z0, log);
    }

    private static void set(LevelChunk chunk, int x, int y, int z, BlockState state) {
        LevelChunkSection s = chunk.getSection(chunk.getSectionIndex(y));
        s.setBlockState(x, y & 15, z, state, false);
    }

    /** The first block on the ray, block by block; null: none of this land. */
    @Nullable
    Vec3 under(Vec3 eye, Vec3 look) {
        Vec3 way = look.normalize();
        for (double d = FROM; d < 2 * TO; d += 0.05) {
            Vec3 at = eye.add(way.scale(d));
            LevelChunk chunk = chunks.get(ChunkPos.asLong(Mth.floor(at.x) >> 4, Mth.floor(at.z) >> 4));
            if (chunk != null && !chunk.getBlockState(BlockPos.containing(at)).isAir()) return at;
        }
        return null;
    }
}
