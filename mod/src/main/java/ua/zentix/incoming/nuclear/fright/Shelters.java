package ua.zentix.incoming.nuclear.fright;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.util.Terrain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * Where villagers hide from a nuclear strike: rooms of the village around its beds and workplaces (vanilla's points of
 * interest), each villager in a cell of its own, away from doors and windows. Unsaved level attachment.
 * <p>
 * Vanilla's own hiding at the bell ({@code Activity.HIDE}) is not used: {@code LocateHidingPlace} sends each villager to a bed
 * drawn at random within 32 blocks, not to the nearest, draws again whenever the villager stands two blocks from the bed, and
 * asks the point-of-interest storage anew every tick for every villager who has arrived.
 * <p>
 * The bell still sounds for real ({@link Tocsin}), and whoever hears it without having seen the flash hides here too.
 * <p>
 * Searches are small steps (one place looked at, one path), and all villagers of a level share {@link #TICK_NANOS} a tick for
 * them: a big village decides over the second or two in which it still covers its eyes. Only chunks already in memory are read.
 */
public final class Shelters {
    /** Reach of the search, blocks: some seven seconds of running. */
    static final int REACH = 48;
    /** Server time for all searches of a level per tick. The last step may overrun it: a search for a way across a village takes 1–3 ms, as any villager's own does. */
    static final long TICK_NANOS = 1_500_000;
    /** A room looked at this long ago is looked at anew: the wave may have opened it. */
    private static final int ROOM_LIFE = 100;
    /** Rooms looked at and paths tried for one villager. */
    private static final int ROOMS = 32, PATHS = 3;
    /** A way this many times the straight line is taken without looking further. */
    private static final double DETOUR = 1.6;
    /** Cells looked at in one room, the fewest that make one, and its most guests. */
    private static final int CELLS = 96, LEAST = 3, GUESTS = 6;
    /** A house may have a doorway without a door; a porch or an awning is open along whole sides. */
    private static final int OPENINGS = 3;
    /** So many of the 25 columns around one who hides have to be covered still, by the roof or a wall, for a house. */
    private static final int HOUSE = 11;
    /** Farther than this from a door or a window is all the same. */
    private static final double SAFE = 4;

    private final Map<BlockPos, Room> rooms = new HashMap<>();
    /** Cells promised to someone, across rooms: two beds of one house make two rooms of the same cells. */
    private final Map<BlockPos, PathfinderMob> taken = new HashMap<>();
    /** Who rings the bell. */
    final Tocsin tocsin = new Tocsin();
    private long tick = Long.MIN_VALUE, spent, worst;
    /** Time the searches are charged by, ns. */
    private LongSupplier clock = System::nanoTime;

    public static Shelters of(ServerLevel level) {
        return level.getData(ModAttachments.SHELTERS);
    }

    /** One room: its cells from the best hidden, none of a place that is no room, and its doors. */
    private record Room(List<BlockPos> cells, List<BlockPos> doors, long seen) {}

    /** A cell in a room, the way there and the room's doors. */
    record Place(BlockPos cell, @Nullable Path path, List<BlockPos> doors) {}

    /** Where somebody already stands, promised to nobody. */
    static Place here(BlockPos cell) {
        return new Place(cell, null, List.of());
    }

    /** Whether a step fits this tick. */
    public boolean admit(long now) {
        if (now != tick) {
            tick = now;
            spent = 0;
        }
        return spent < TICK_NANOS;
    }

    private void charge(long since) {
        spent += clock.getAsLong() - since;
        worst = Math.max(worst, spent);
    }

    /** The searches of this level are charged by {@code nanos}, not by how fast the machine is; {@code null}: by real time again. */
    public void clockForTest(@Nullable LongSupplier nanos) {
        clock = nanos == null ? System::nanoTime : nanos;
    }

    /** The most this level spent on searches in one tick, ns (for tests). */
    public long worst() {
        return worst;
    }

    /** Lets go of those who died or were unloaded: they have no goal left that would end their story here. */
    void forget(long now) {
        taken.values().removeIf(Shelters::gone);
        rooms.values().removeIf(old -> now - old.seen > ROOM_LIFE);
        tocsin.forget();
    }

    static boolean gone(LivingEntity e) {
        return e.isRemoved() || !e.isAlive();
    }

    /** How many mobs are held here (for tests). */
    int held() {
        return taken.size() + tocsin.held();
    }

    void leave(BlockPos cell) {
        taken.remove(cell);
    }

    /** One villager's search, a step a call. */
    final class Search {
        private final PathfinderMob mob;
        /** Cells it has tried to get into in vain. */
        private final Set<BlockPos> shut;
        @Nullable
        private List<BlockPos> places;
        private int next, looked, paths;
        @Nullable
        private Place best;
        private boolean done;
        /** The nearest village bell in reach; known with the first step. */
        @Nullable
        private BlockPos bell;

        Search(PathfinderMob mob, Set<BlockPos> shut) {
            this.mob = mob;
            this.shut = shut;
        }

        boolean done() {
            return done;
        }

        @Nullable
        BlockPos bell() {
            return bell;
        }

        /** The place found, promised to this villager; {@code null}: none in reach. After {@link #done}. */
        @Nullable
        Place take() {
            return best;
        }

        /** Steps while they fit this tick. */
        void work(ServerLevel level, long now) {
            // no way is found from the air: just spawned or in a jump
            while (!done && (mob.onGround() || mob.isInLiquid()) && admit(now)) {
                long t0 = clock.getAsLong();
                try {
                    step(level, now);
                } finally {
                    charge(t0);
                }
            }
        }

        private void step(ServerLevel level, long now) {
            if (places == null) {
                List<BlockPos> bells = new ArrayList<>();
                places = near(level, mob.blockPosition(), bells);
                if (!bells.isEmpty()) bell = bells.getFirst();
                return;
            }
            // a way without a great detour is good enough: every further search costs as much as the first
            if (next >= places.size() || looked >= ROOMS || paths >= PATHS
                    || best != null && best.path.getNodeCount() <= DETOUR * Math.sqrt(best.cell.distSqr(mob.blockPosition())) + 4) {
                done = true;
                return;
            }
            BlockPos at = places.get(next++);
            looked++;
            BlockPos cell = freeCell(level, at, now);
            if (cell == null) return;
            paths++;
            Path path = Ways.find(mob, cell, REACH, 0, shut);
            if (path == null || !path.canReach() || best != null && path.getNodeCount() >= best.path.getNodeCount()) return;
            if (best != null) leave(best.cell);
            taken.put(cell, mob);
            best = new Place(cell, path, rooms.get(at).doors);
        }

        /** Given up: what it was promised is free again. */
        void drop() {
            if (best != null) leave(best.cell);
            best = null;
            done = true;
        }
    }

    /** A way anew for one already running or hiding, within the same share of a tick; {@code null}: none, ask {@link #admit} first. */
    @Nullable
    Path again(PathfinderMob mob, BlockPos cell, Set<BlockPos> shut) {
        return again(mob, cell, REACH, 0, shut);
    }

    /** As {@link Ways#find}. */
    @Nullable
    public Path again(PathfinderMob mob, BlockPos to, double range, int near, Set<BlockPos> shut) {
        long t0 = clock.getAsLong();
        try {
            return Ways.find(mob, to, range, near, shut);
        } finally {
            charge(t0);
        }
    }

    /**
     * Beds and workplaces around, nearest first; storage of chunks not in memory would be read from disk, so they are left out.
     *
     * @param bells filled with the village bells around, nearest first
     */
    private static List<BlockPos> near(ServerLevel level, BlockPos from, List<BlockPos> bells) {
        PoiManager poi = level.getPoiManager();
        List<Pair<Double, BlockPos>> found = new ArrayList<>();
        int r = REACH / 16 + 1;
        ChunkPos c = new ChunkPos(from);
        for (int x = c.x - r; x <= c.x + r; x++) {
            for (int z = c.z - r; z <= c.z + r; z++) {
                if (!Terrain.ready(level, x, z)) continue;
                poi.getInChunk(t -> t.is(PoiTypes.HOME) || t.is(PoiTypeTags.ACQUIRABLE_JOB_SITE) || t.is(PoiTypes.MEETING), new ChunkPos(x, z), PoiManager.Occupancy.ANY)
                        .forEach(p -> {
                            double d = p.getPos().distSqr(from);
                            if (d > REACH * REACH) return;
                            if (p.getPoiType().is(PoiTypes.MEETING)) bells.add(p.getPos());
                            else found.add(Pair.of(d, p.getPos()));
                        });
            }
        }
        found.sort(Comparator.comparingDouble(Pair::getFirst));
        bells.sort(Comparator.comparingDouble(b -> b.distSqr(from)));
        return found.stream().map(Pair::getSecond).toList();
    }

    @Nullable
    private BlockPos freeCell(ServerLevel level, BlockPos at, long now) {
        Room room = rooms.get(at);
        if (room == null || now - room.seen > ROOM_LIFE) {
            if (rooms.size() > 512) rooms.values().removeIf(old -> now - old.seen > ROOM_LIFE);
            List<BlockPos> doors = new ArrayList<>();
            rooms.put(at, room = new Room(cells(level, at, doors), doors, now));
        }
        // one who died, was unloaded or became a zombie has no goal left to give its cell back
        taken.values().removeIf(Shelters::gone);
        int guests = 0;
        for (BlockPos p : room.cells) if (taken.containsKey(p)) guests++;
        if (guests >= GUESTS) return null;
        for (BlockPos p : room.cells) if (!taken.containsKey(p)) return p;
        return null;
    }

    /**
     * The room at a bed or a workplace: every cell one can walk to without passing a door, under a roof. Best hidden first;
     * empty if it is no room (open to the sky, or with whole sides open).
     *
     * @param doors filled with its doors
     */
    private static List<BlockPos> cells(ServerLevel level, BlockPos at, List<BlockPos> doors) {
        Set<BlockPos> seen = new HashSet<>();
        List<BlockPos> in = new ArrayList<>(), exposed = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(at);
        queue.add(at);
        int openings = 0;
        while (!queue.isEmpty() && in.size() < CELLS) {
            BlockPos p = queue.remove();
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos side = p.relative(dir);
                if (!Terrain.ready(level, side)) return List.of();
                if (door(level, side)) doors.add(side);
                if (door(level, side) || glass(level, side) || glass(level, side.above())) exposed.add(side);
                for (int dy = 0; dy <= 2; dy++) {
                    BlockPos q = side.above(dy == 2 ? -1 : dy);
                    if (!stands(level, q)) continue;
                    if (!seen.add(q)) break;
                    if (Terrain.height(level, Heightmap.Types.MOTION_BLOCKING, q.getX(), q.getZ()) <= q.getY() + 1) {
                        exposed.add(q);
                        if (++openings > OPENINGS) return List.of();
                    } else {
                        in.add(q);
                        queue.add(q);
                    }
                    break;
                }
            }
        }
        if (in.size() < LEAST) return List.of();
        Map<BlockPos, Double> safe = new HashMap<>();
        for (BlockPos p : in) {
            double d = SAFE;
            for (BlockPos e : exposed) d = Math.min(d, Math.sqrt(p.distSqr(e)));
            safe.put(p, d);
        }
        // on the floor, not on a bench or a chest
        in.sort(Comparator.comparing((BlockPos p) -> p.getY() > at.getY()).thenComparingDouble(p -> -safe.get(p)));
        return in;
    }

    private static boolean door(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getBlock() instanceof DoorBlock;
    }

    private static boolean glass(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.is(Tags.Blocks.GLASS_PANES) || s.is(Tags.Blocks.GLASS_BLOCKS);
    }

    /** Whether a villager stands at {@code p}: free to the head, a floor under the feet, no door. */
    static boolean stands(ServerLevel level, BlockPos p) {
        if (door(level, p)) return false;
        BlockState s = level.getBlockState(p);
        if (!s.getFluidState().isEmpty() || top(level, p) > 0.2 || top(level, p.above()) > 0) return false;
        // on a carpet the head is higher
        if (top(level, p) > 0 && top(level, p.above(2)) > 0) return false;
        return top(level, p.below()) >= 0.9 && !level.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.FENCES)
                && !level.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.WALLS);
    }

    private static double top(ServerLevel level, BlockPos p) {
        VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
        return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
    }

    /** Opens the door the mob's way leads through now. Vanilla's villagers look for one only once a second, too seldom for one who runs. */
    static void open(ServerLevel level, PathfinderMob mob) {
        Path path = mob.getNavigation().getPath();
        if (path == null || path.isDone()) return;
        for (int i = Math.max(0, path.getNextNodeIndex() - 1); i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + 2); i++) {
            BlockPos p = path.getNodePos(i);
            if (!p.closerToCenterThan(mob.position(), 1.8) || !Terrain.ready(level, p)) continue;
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof DoorBlock door && s.is(net.minecraft.tags.BlockTags.MOB_INTERACTABLE_DOORS) && !door.isOpen(s)) door.setOpen(mob, level, s, p, true);
        }
    }

    /** One who hides pulls an open door within reach shut, unless somebody comes through it. */
    static void shut(ServerLevel level, PathfinderMob mob, List<BlockPos> doors) {
        for (BlockPos p : doors) {
            if (!p.closerToCenterThan(mob.position(), 7) || !Terrain.ready(level, p)) continue;
            BlockState s = level.getBlockState(p);
            if (!(s.getBlock() instanceof DoorBlock door) || !s.is(net.minecraft.tags.BlockTags.MOB_INTERACTABLE_DOORS) || !door.isOpen(s)) continue;
            var in = new net.minecraft.world.phys.AABB(p);
            if (level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, in.inflate(3),
                    e -> e.getBoundingBox().intersects(in) || e instanceof PathfinderMob m && Frights.goal(m) instanceof FrightGoal g && g.onTheWay()).isEmpty()) door.setOpen(mob, level, s, p, false);
        }
    }

    /** Whether {@code p} is in a room, not under a porch or an awning; costs as a search does, ask {@link #admit} first. */
    boolean in(ServerLevel level, BlockPos p) {
        long t0 = clock.getAsLong();
        try {
            return !cells(level, p, new ArrayList<>()).isEmpty();
        } finally {
            charge(t0);
        }
    }

    /** Whether the house around {@code p} is gone. A hole in the roof is no reason to run out under the cloud. */
    static boolean ruined(ServerLevel level, BlockPos p) {
        if (!open(level, p)) return false;
        int roof = 0;
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, 0, -2), p.offset(2, 0, 2))) if (!open(level, q)) roof++;
        return roof < HOUSE;
    }

    /** Whether the sky is over {@code p}. */
    static boolean open(ServerLevel level, BlockPos p) {
        return Terrain.ready(level, p) && Terrain.height(level, Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) <= p.getY() + 1;
    }
}
