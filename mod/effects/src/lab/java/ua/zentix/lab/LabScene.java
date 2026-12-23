package ua.zentix.lab;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Something to look at in the game without Incoming: {@code tools/parts_shots.sh}. A part adds its scenes to {@link #ALL}. */
public interface LabScene {
    /** Server thread; {@code at}: first air over the flat ground. */
    void build(ServerLevel level, BlockPos at);

    void start(ServerLevel level, BlockPos at);

    /** The eye and what it looks at, from {@code at}. */
    default Vec3 eye() {
        return new Vec3(-7, 3, -14);
    }

    default Vec3 target() {
        return new Vec3(2, 3, 0);
    }

    /** How long a film of it is ({@code tools/lab_film.sh}), s; it starts after the first. */
    default double lasts() {
        return 8;
    }

    Map<String, LabScene> ALL = and(Map.of("deep", new DeepCharge(2400, 10)), Map.of("flats", KnockedOut.CORNER, "cut", KnockedOut.CUT, "cottage", KnockedOut.COTTAGE, "blast", BlastScene.FIELD, "blast-house", BlastScene.HOUSE, "blast-inside", BlastScene.INSIDE,
            "blast-pond", BlastScene.POND, "blast-pool", BlastScene.POOL, "example", new LabScene() {
        @Override
        public void build(ServerLevel level, BlockPos at) {
            for (int x = -3; x <= 7; x++) for (int y = 0; y < 5; y++)
                level.setBlockAndUpdate(at.offset(x, y, 0), (x < 5 ? Blocks.OAK_PLANKS : Blocks.BRICKS).defaultBlockState());
        }

        @Override
        public void start(ServerLevel level, BlockPos at) {
            Example.pop(level, Vec3.atLowerCornerOf(at).add(2, 1, -.5), 1);
        }
    }, "lamps", new LabScene() { // client/LampCheck
        @Override public void build(ServerLevel level, BlockPos at) {}
        @Override public void start(ServerLevel level, BlockPos at) {}
        @Override public Vec3 eye() { return new Vec3(14, 9, -12); }
        @Override public Vec3 target() { return new Vec3(14, 0, 3); }
    }));

    /** {@link Map#of} takes ten. */
    private static Map<String, LabScene> and(Map<String, LabScene> a, Map<String, LabScene> b) {
        Map<String, LabScene> all = new HashMap<>(a);
        all.putAll(b);
        return Map.copyOf(all);
    }
}
