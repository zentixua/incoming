package ua.zentix.blast.run;

import dev.ryanhcode.sable.companion.SubLevelAccess;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Contraptions;
import ua.zentix.base.api.Craft;

/** Blocks that move as one, whoever moves them: what a burst asks of them and does to them. Server thread, but for what is read once when it is made. */
interface Body {
    UUID id();

    /** Its blocks as they are when it is asked; the box that holds them, in its frame. */
    BlockWindow window(ServerLevel level);

    BoundingBox box();

    /** In the world. */
    AABB bounds();

    boolean there();

    /** {@code point}: in its frame. */
    Craft.Pose pose(ServerLevel level, Vec3 point);

    /** That point of the world in its frame. */
    Vec3 own(Vec3 world);

    boolean has(ServerLevel level, BlockPos at, Block of);

    /** Gives all of it this speed, m/s, both in its frame. */
    void push(Vec3 at, Vec3 speed);

    /** They leave it: what is whole and empty flies off, the rest breaks where it is. */
    void explode(ServerLevel level, Blasts.Waiting w, BlockWindow decided, List<Thrown.Piece> pieces, Thrown flies);

    /** What may be parts of it that its mod has made since. */
    List<Body> others(ServerLevel level, Vec3 at, double radius);

    static List<Body> near(ServerLevel level, Vec3 at, double radius) {
        List<Body> l = new ArrayList<>(Flying.near(level, at, radius));
        for (Contraptions.Moving m : Contraptions.near(level, at, radius)) l.add(new Rolling(m));
        return l;
    }

    /** Whole, as a piece: not what answers an explosion itself, nor what holds water. */
    private static boolean flies(BlockState s) {
        return s.getFluidState().isEmpty() && !Reaction.own(s) && Matter.of(s).solid();
    }

    /** One of Sable's. */
    record Flying(SubLevelAccess sub, UUID id, BoundingBox box) implements Body {
        static List<Body> near(ServerLevel level, Vec3 at, double radius) {
            List<Body> l = new ArrayList<>();
            for (SubLevelAccess s : Craft.near(level, at, radius)) {
                UUID id = Craft.uniqueId(s);
                if (id != null) l.add(new Flying(s, id, Craft.plotBox(s)));
            }
            return l;
        }

        @Override
        public BlockWindow window(ServerLevel level) {
            return BlockWindow.shot(level, box);
        }

        @Override
        public AABB bounds() {
            return sub.boundingBox().toMojang();
        }

        @Override
        public boolean there() {
            return Craft.there(sub);
        }

        @Override
        public Craft.Pose pose(ServerLevel level, Vec3 point) {
            return Craft.pose(level, sub, point);
        }

        @Override
        public Vec3 own(Vec3 world) {
            return Craft.toPlot(sub, world);
        }

        @Override
        public boolean has(ServerLevel level, BlockPos at, Block of) {
            var chunk = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
            return chunk != null && chunk.getBlockState(at).is(of);
        }

        @Override
        public void push(Vec3 at, Vec3 speed) {
            Craft.push(sub, at, speed);
        }

        @Override
        public void explode(ServerLevel level, Blasts.Waiting w, BlockWindow decided, List<Thrown.Piece> pieces, Thrown flies) {
            List<BlockPos> blocks = new ArrayList<>();
            for (Thrown.Piece p : pieces) blocks.add(p.at());
            // chunks closed to the explosion: the craft's own, and those it is over
            blocks.removeIf(b -> level.getChunkSource().getChunkNow(b.getX() >> 4, b.getZ() >> 4) == null || w.shut().contains(ChunkPos.asLong(b)) || w.shut().contains(ChunkPos.asLong(BlockPos.containing(Craft.toWorld(level, Vec3.atCenterOf(b))))));
            if (blocks.isEmpty()) return;
            w.author().spare(level, blocks);
            BlockWriter writer = BlockWriter.of(level, w.cause());
            if (w.cause().may().falls()) {
                Map<BlockPos, BlockState> was = new HashMap<>();
                Map<BlockPos, Vec3> speed = new HashMap<>();
                for (Thrown.Piece p : pieces) if (p.speed() != null) speed.put(p.at(), p.speed());
                for (BlockPos p : blocks) {
                    BlockState s = decided.at(p.getX(), p.getY(), p.getZ());
                    // as it is, not as it was: a stair may have turned since
                    if (speed.containsKey(p) && !s.hasBlockEntity() && flies(s)) was.put(p, level.getBlockState(p));
                }
                for (BlockPos p : writer.takenFrom(id, decided, List.copyOf(was.keySet()))) flies.leaves(was.get(p), Craft.toWorld(level, Vec3.atCenterOf(p)), speed.get(p));
                // one the writer refused is asked of nobody again
                blocks.removeIf(was::containsKey);
            }
            if (!blocks.isEmpty()) writer.explodedOn(id, decided, blocks, w.x());
        }

        @Override
        public List<Body> others(ServerLevel level, Vec3 at, double radius) {
            return near(level, at, radius);
        }
    }

    /** A train's carriage or another contraption of Create's. Its rails, bearing or cart decide how it moves, so no push is given to it. */
    record Rolling(Contraptions.Moving m) implements Body {
        @Override
        public UUID id() {
            return m.id();
        }

        @Override
        public BlockWindow window(ServerLevel level) {
            return m.window();
        }

        @Override
        public BoundingBox box() {
            return m.box();
        }

        @Override
        public AABB bounds() {
            return m.entity().getBoundingBox();
        }

        @Override
        public boolean there() {
            return m.there();
        }

        @Override
        public Craft.Pose pose(ServerLevel level, Vec3 point) {
            return Contraptions.pose(m, point);
        }

        @Override
        public Vec3 own(Vec3 world) {
            return Contraptions.pose(m, Vec3.ZERO).own(world);
        }

        @Override
        public boolean has(ServerLevel level, BlockPos at, Block of) {
            return Contraptions.has(m, at, of);
        }

        @Override
        public void push(Vec3 at, Vec3 speed) {}

        @Override
        public void explode(ServerLevel level, Blasts.Waiting w, BlockWindow decided, List<Thrown.Piece> pieces, Thrown flies) {
            Map<BlockPos, Vec3> speed = new HashMap<>();
            for (Thrown.Piece p : pieces) speed.put(p.at(), p.speed());
            List<BlockPos> blocks = new ArrayList<>(speed.keySet());
            Craft.Pose as = Contraptions.pose(m, Vec3.atCenterOf(BlockPos.ZERO));
            // what is shut to the burst are chunks of its own world
            ServerLevel in = m.level();
            blocks.removeIf(b -> in == level && w.shut().contains(ChunkPos.asLong(BlockPos.containing(as.world(Vec3.atCenterOf(b), 0)))));
            if (Contraptions.laid(m, BlockPos.ZERO) != null) {
                stopped(level, w, decided, blocks, speed, flies);
                return;
            }
            boolean falls = w.cause().may().falls();
            Map<Craft.Pose, List<Contraptions.Gone>> parts = new IdentityHashMap<>();
            List<BlockWriter.Guest> here = new ArrayList<>();
            for (Contraptions.Gone g : Contraptions.loses(in, BlockWriter.of(in, w.cause()), m, blocks)) {
                Vec3 v = speed.get(g.own());
                if (g.in() != level) {
                    // beyond the portal: another world's burst it is not, it comes apart as it falls
                    BlockWriter.exploded(g.in(), List.of(new BlockWriter.Guest(BlockPos.containing(g.at()), g.is(), g.holds(), g.goods())), new Explosion(g.in(), null, g.at().x, g.at().y, g.at().z, w.x().radius(), false, w.x().getBlockInteraction()));
                    continue;
                }
                if (!falls || g.holds() != null || g.goods() != null || !flies(g.is()) || !g.loose() && v == null) here.add(new BlockWriter.Guest(BlockPos.containing(g.at()), g.is(), g.holds(), g.goods()));
                else if (g.loose()) parts.computeIfAbsent(g.as(), k -> new ArrayList<>()).add(g);
                else flies.leaves(g.is(), g.at(), v);
            }
            BlockWriter.exploded(level, here, w.x());
            parts.forEach((of, l) -> flies.parts(l, of));
        }

        /** What moved it is gone, and Create has laid its blocks down where they were: they are the world's now, and go from there. */
        private void stopped(ServerLevel level, Blasts.Waiting w, BlockWindow decided, List<BlockPos> blocks, Map<BlockPos, Vec3> speed, Thrown flies) {
            BlockWriter writer = BlockWriter.of(level, w.cause());
            Map<BlockPos, BlockState> is = new HashMap<>();
            Map<BlockPos, Vec3> thrown = new HashMap<>();
            BlockWriter.Portion taken = new BlockWriter.Portion();
            for (BlockPos p : blocks) {
                BlockPos at = Contraptions.laid(m, p);
                if (at == null || !writer.ready(at)) continue;
                BlockState s = level.getBlockState(at);
                if (s.isAir() || !s.is(decided.at(p.getX(), p.getY(), p.getZ()).getBlock())) continue;
                is.put(at, s);
                if (!w.cause().may().falls() || speed.get(p) == null || s.hasBlockEntity() || !flies(s)) continue;
                thrown.put(at, speed.get(p));
                taken.add(at, s, Blocks.AIR.defaultBlockState());
            }
            List<BlockPos> gone = new ArrayList<>(writer.set(taken));
            for (BlockPos at : gone) flies.leaves(is.get(at), Vec3.atCenterOf(at), thrown.get(at));
            List<BlockPos> rest = new ArrayList<>(is.keySet());
            rest.removeAll(thrown.keySet());
            gone.addAll(writer.exploded(new BlockWindow() {
                @Override
                public BlockState at(int x, int y, int z) {
                    return is.getOrDefault(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                }

                @Override
                public boolean known(int x, int y, int z) {
                    return true;
                }
            }, rest, w.x()));
            writer.wake(gone);
        }

        @Override
        public List<Body> others(ServerLevel level, Vec3 at, double radius) {
            return List.of();
        }
    }
}
