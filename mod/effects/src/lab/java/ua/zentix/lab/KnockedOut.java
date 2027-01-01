package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.blast.api.Detonation;
import ua.zentix.destruction.api.Destruction;

/**
 * A house with a box of its blocks knocked out: what it held falls.
 *
 * @param from  first and last corner of the box, from the house's corner
 * @param blow  where the push comes from
 * @param floors 0: the cottage
 */
record KnockedOut(int floors, BlockPos from, BlockPos to, Vec3 blow, Vec3 eye, Vec3 target, double lasts) implements LabScene {
    static final KnockedOut CORNER = new KnockedOut(9, new BlockPos(0, 0, 4), new BlockPos(11, 6, 12), new Vec3(5, 2, 14), new Vec3(48, 20, 60), new Vec3(14, 12, 6), 12);
    /** The same with smoke in the rooms that fall: it goes down with them. */
    static final LabScene SMOKY = new LabScene() {
        @Override
        public void build(ServerLevel level, BlockPos at) {
            CORNER.build(level, at);
        }

        @Override
        public void start(ServerLevel level, BlockPos at) {
            for (int s = 4; s < 8; s++) Detonation.of(Vec3.atLowerCornerOf(at).add(4, 4 * s + 1.5, 10), .3, House.cause()).fuel(12).go(level, a -> {});
            CORNER.start(level, at);
        }

        @Override
        public Vec3 eye() {
            return new Vec3(-14, 16, 44);
        }

        @Override
        public Vec3 target() {
            return new Vec3(8, 14, 8);
        }

        @Override
        public double lasts() {
            return 7;
        }
    };
    static final KnockedOut CUT = new KnockedOut(9, BlockPos.ZERO, new BlockPos(32, 3, 12), new Vec3(16, 0, 6), new Vec3(48, 22, 60), new Vec3(16, 12, 6), 12);
    /** A tower of 167,000 blocks lets go whole: how long the frame is in which so much leaves the world (LAB_LIVE). {@code LAB_STOREYS}: another height. */
    static final LabScene GREAT = new LabScene() {
        private static final int WIDE = 49;

        @Override
        public void build(ServerLevel level, BlockPos at) {
            House.flats(level, at, WIDE, WIDE, Integer.getInteger("zentix.lab.storeys", 44));
        }

        @Override
        public void start(ServerLevel level, BlockPos at) {
            Destruction.Event e = Destruction.open(level, at.offset(WIDE / 2, 0, WIDE / 2), House.cause());
            for (BlockPos p : BlockPos.betweenClosed(at, at.offset(WIDE - 1, 2, WIDE - 1))) e.remove(p.immutable(), new Vec3(0, -1, 0), false);
            e.close();
        }

        @Override
        public Vec3 eye() {
            return new Vec3(84, 70, 92);
        }

        @Override
        public Vec3 target() {
            return new Vec3(24, 70, 24);
        }
    };
    /** The flats fall, and ten seconds later somebody builds where they stood with more kinds of block than a section had before. */
    static final LabScene BUILT = new LabScene() {
        private static final int LOOKS = 60;

        @Override
        public void build(ServerLevel level, BlockPos at) {
            CUT.build(level, at);
        }

        @Override
        public void start(ServerLevel level, BlockPos at) {
            CUT.start(level, at);
            int from = level.getServer().getTickCount();
            NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
                if (e.getServer().getTickCount() != from + 200) return;
                for (int i = 1, n = 0; n < LOOKS; i++) {
                    BlockState s = Block.stateById(i);
                    if (s.isSolidRender(level, at)) level.setBlock(at.offset(1 + n % 10, 24, 1 + n++ / 10), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            });
        }

        @Override
        public Vec3 eye() {
            return CUT.eye();
        }

        @Override
        public Vec3 target() {
            return CUT.target();
        }
    };
    static final KnockedOut COTTAGE = new KnockedOut(0, BlockPos.ZERO, new BlockPos(8, 2, 4), new Vec3(4, 1, -2), new Vec3(-7, 6, -13), new Vec3(4, 3, 3), 8);

    @Override
    public void build(ServerLevel level, BlockPos at) {
        if (floors == 0) House.cottage(level, at);
        else House.flats(level, at, 33, 13, floors);
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        Destruction.Event e = Destruction.open(level, at.offset(4, 0, 6), House.cause());
        for (BlockPos p : BlockPos.betweenClosed(at.offset(from), at.offset(to))) {
            Vec3 way = Vec3.atCenterOf(p).subtract(Vec3.atLowerCornerOf(at)).subtract(blow);
            e.remove(p.immutable(), way.normalize().scale(18 / (1 + way.length() * .3)), (p.getX() + p.getZ() + p.getY()) % 3 == 0);
        }
        e.close();
    }
}
