package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Contraptions;
import ua.zentix.base.api.Craft;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.api.Flown;

/** What one burst has thrown out of craft: it flies as the pieces of any fall, lies down where there is room or comes apart. Each block is one: it lies there, or its item does. Server thread. */
final class Thrown implements Flown {
    /** A block that leaves its craft: where in the craft's frame, how fast in the world, m/s; null: it is dust. */
    record Piece(BlockPos at, @Nullable Vec3 speed) {}

    private final ServerLevel level;
    private final Cause cause;
    private final Explosion x;
    private final Map<Object, BlockState> is = new HashMap<>();
    private List<Body> now = new ArrayList<>();
    private int next;

    Thrown(ServerLevel level, Blasts.Waiting w) {
        this.level = level;
        cause = w.cause();
        x = w.x();
    }

    /** It has left its craft; {@code from}: its middle, in the world. Flies with the others at {@link #go}. */
    void leaves(BlockState block, Vec3 from, Vec3 speed) {
        Integer key = next++;
        is.put(key, block);
        now.add(new Body(key, BlockPos.containing(from), block, speed, 0));
    }

    /** These have lost their hold on what moves so: they fly on as one, as it moved. */
    void parts(List<Contraptions.Gone> all, Craft.Pose as) {
        List<Of> blocks = new ArrayList<>();
        for (Contraptions.Gone g : all) {
            Integer key = next++;
            is.put(key, g.is());
            blocks.add(new Of(key, g.own(), g.is()));
        }
        double[] r = as.axes();
        // by columns
        Matrix3f turn = new Matrix3f((float) r[0], (float) r[3], (float) r[6], (float) r[1], (float) r[4], (float) r[7], (float) r[2], (float) r[5], (float) r[8]);
        Destruction.fly(level, cause, new Part(blocks, BlockPos.containing(as.point()), as.at(), turn.getNormalizedRotation(new Quaternionf()), as.speed(), as.spin()), this);
    }

    void go() {
        if (now.isEmpty()) return;
        List<Body> all = now;
        now = new ArrayList<>();
        Destruction.fly(level, cause, all, this);
    }

    @Override
    public void lies(Object key, BlockPos at, BlockState as) {
        is.remove(key);
        BlockWriter writer = BlockWriter.of(level, cause);
        if (cause.may().rubbleStays() && writer.ready(at) && level.getBlockState(at).canBeReplaced() && writer.put(at, as, null)) writer.wake(List.of(at));
        else drops(as, at, true);
    }

    @Override
    public void bits(Object key, BlockPos at) {
        drops(is.remove(key), at, false);
    }

    @Override
    public void knocks(Object key, BlockPos at, Direction face, double peak, double push, double speed) {}

    /** {@code whole}: nothing has happened to it; else as many as the game leaves of what an explosion breaks. */
    private void drops(@Nullable BlockState s, BlockPos at, boolean whole) {
        if (s == null || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS) || level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) == null) return;
        if (!whole && x.getBlockInteraction() == Explosion.BlockInteraction.DESTROY_WITH_DECAY && level.random.nextFloat() * Math.max(1, x.radius()) > 1) return;
        for (var i : Block.getDrops(s, level, at, null)) Block.popResource(level, at, i);
    }
}
