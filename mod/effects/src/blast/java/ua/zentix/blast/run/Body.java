package ua.zentix.blast.run;

import dev.ryanhcode.sable.companion.SubLevelAccess;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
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
                    if (speed.containsKey(p) && !s.hasBlockEntity() && s.getFluidState().isEmpty() && !Reaction.own(s) && Matter.of(s).solid()) was.put(p, level.getBlockState(p));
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
            List<BlockPos> blocks = new ArrayList<>();
            for (Thrown.Piece p : pieces) blocks.add(p.at());
            blocks.removeIf(b -> w.shut().contains(ChunkPos.asLong(BlockPos.containing(Contraptions.pose(m, Vec3.atCenterOf(b)).at()))));
            Contraptions.explode(level, BlockWriter.of(level, w.cause()), m, blocks, w.x());
        }

        @Override
        public List<Body> others(ServerLevel level, Vec3 at, double radius) {
            return List.of();
        }
    }
}
