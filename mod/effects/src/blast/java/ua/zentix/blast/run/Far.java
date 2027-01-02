package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Load;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Reach;
import ua.zentix.blast.law.Wave;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.front.OneFront;

/**
 * The wave beyond the blocks it was followed through, for glass. It ends where no pane breaks any more, by the law of glass and by nothing else: of 100 kg on the ground the middling pane goes up to some 120 m, of 96 t to 1.7 km. What stands
 * between, a hill, a town, a house round the charge, is the engine's own front's to say ({@link OneFront}): worked once for the charge, by who first has glass to ask about, 0.2 s of a worker for 50 kg and 0.7 s for 96 t.
 */
final class Far implements Load.Field {
    /** Weaker panes than the one asked, and the reflection at a wall on both sides (est.). */
    private static final double WEAKER = 1.3;
    private static final Stuff PANE = Stuff.of(Material.GLASS, 1), ROCK = Stuff.of(Material.ROCK, 1).even();
    private static final Cells ONE = (x, y, z) -> (x | y | z) == 0 ? PANE : Stuff.AIR;
    /**
     * kg as it works, some 50 on the ground: a smaller one, a TNT with them, is told by what came out at its rim. To copy the heights round each of a chain of TNT took 0.2 ms of the tick, and its front would take a worker 0.2 s.
     */
    private static final double GREAT = 90;
    /** Blocks before a pane, towards the charge, where the wave that comes to it is looked at: in its own wall there is none. */
    private static final int[] BEFORE = {1, 3, 5};

    private final Vec3 middle;
    private final double kg, near, reach;
    /** Null: what came out at the rim is told by the charge itself, as in the open from there on. */
    private final @Nullable Ground ground;
    private @Nullable OneFront front;

    /** @param near the blocks' own law has said what goes up to here, m; 0 where it may break nothing: panes go by the shatter rule alone */
    private Far(Vec3 middle, double kg, double near, double reach, @Nullable Ground ground) {
        this.middle = middle;
        this.kg = kg;
        this.near = near;
        this.reach = reach;
        this.ground = ground;
    }

    /** Null: nothing breaks out there. Server thread. {@code from}: up to here another law has said which panes go. */
    static @Nullable Far of(ServerLevel level, Vec3 at, Blast blast, boolean breaks, double from) {
        double[] w = blast.wave.from();
        double near = blast.wave.radius(), least = Math.max(near, from);
        if (near == 0) return null;
        boolean by = w[3] > GREAT;
        double kg = by ? w[3] : blast.wave.beyond(), reach = reach(kg, least);
        if (!(kg > .5) || reach <= (breaks ? least : 0)) return null;
        return new Far(at, kg, breaks ? least : 0, reach, by ? new Ground(level, at, reach) : null);
    }

    private static double reach(double kg, double from) {
        double r = from;
        while (Break.breaks(Break.ask(ONE, 0, 0, 0, WEAKER * Shock.peak(r, kg), WEAKER * Shock.impulse(r, kg), 1, 0, 0))) r *= 1.05;
        return r;
    }

    @Override
    public boolean at(double x, double y, double z, double[] out) {
        double d = Math.max(.5, Math.sqrt(middle.distanceToSqr(x, y, z)));
        if (d <= near || d > reach) return false;
        double peak = 1, push = 1;
        if (ground != null) {
            OneFront f = front();
            peak = push = 0;
            for (int k : BEFORE) {
                int a = Mth.floor(x + k * (middle.x - x) / d), b = Mth.floor(y + Math.max(0, k * (middle.y - y) / d)), c = Mth.floor(z + k * (middle.z - z) / d);
                peak = Math.max(peak, f.share(a, b, c, false));
                push = Math.max(push, f.share(a, b, c, true));
            }
            if (peak <= 0) return false;
        }
        out[0] = peak * Shock.peak(d, kg);
        out[1] = push * Shock.impulse(d, kg);
        out[2] = d / Shock.SOUND;
        return true;
    }

    private synchronized OneFront front() {
        if (front != null) return front;
        OneFront f = new OneFront(ground, Mth.floor(middle.x), Mth.floor(middle.y), Mth.floor(middle.z), OneFront.Wave.tnt(kg), (int) Math.ceil(reach));
        f.field((x, y, z, s) -> {});
        return front = f;
    }

    @Override
    public double reach() {
        return reach;
    }

    @Override
    public Vec3 middle() {
        return middle;
    }

    /** The land as it was: by blocks round the charge, farther off by the height of each column. What is not in memory shades nothing. */
    private static final class Ground implements OneFront.Land {
        private final Long2ObjectOpenHashMap<Object> tops = new Long2ObjectOpenHashMap<>();
        private final int bottom, bits, floor;
        private final BlockPos at;
        private final double reach;
        private final BoundingBox box;
        private final BlockWindow window;
        private Sections blocks;
        private int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;

        /** Server thread: the heights are only copied. */
        Ground(ServerLevel level, Vec3 at, double reach) {
            bottom = level.getMinBuildHeight();
            bits = Mth.ceillog2(level.getHeight() + 1);
            floor = Mth.floor(at.y);
            this.at = BlockPos.containing(at);
            this.reach = reach;
            int cx = Mth.floor(at.x) >> 4, cz = Mth.floor(at.z) >> 4, r = (int) Math.ceil(reach / 16) + 1;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                LevelChunk c = level.getChunkSource().getChunkNow(cx + x, cz + z);
                if (c != null) tops.put(ChunkPos.asLong(cx + x, cz + z), c.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES).getRawData().clone());
            }
            box = new BoundingBox(BlockPos.containing(at)).inflatedBy(Wave.FURTHEST + 2);
            window = BlockWindow.shot(level, box);
        }

        /** By who works the front, alone. */
        private void read() {
            blocks = new Sections(window, box).even();
            for (var e : tops.long2ObjectEntrySet()) {
                SimpleBitStorage s = new SimpleBitStorage(bits, 256, (long[]) e.getValue());
                int[] t = new int[256];
                for (int i = 0; i < 256; i++) {
                    t[i] = bottom + s.get(i) - 1;
                    low = Math.min(low, t[i]);
                    high = Math.max(high, t[i]);
                }
                e.setValue(t);
            }
            // a shaft to the bottom of the world asks for no more than the front could go down it
            low = Math.max(Math.min(low, floor), floor - OneFront.N) - 1;
            high = Math.max(high, floor);
            // over the highest block the front takes all for open sky and lit; over a charge in a house or a cave it is not
            if (Reach.roof(this, at.getX(), floor, at.getZ(), OneFront.N)) high = Math.max(high, floor + (int) reach);
        }

        @Override
        public int top(int x, int z) {
            return tops.get(ChunkPos.asLong(x >> 4, z >> 4)) instanceof int[] t ? t[x & 15 | (z & 15) << 4] : low() - 1;
        }

        @Override
        public Stuff at(int x, int y, int z) {
            if (y > top(x, z)) return Stuff.AIR;
            return box.isInside(x, y, z) ? blocks.at(x, y, z) : ROCK;
        }

        @Override
        public int low() {
            if (blocks == null) read();
            return low;
        }

        @Override
        public int high() {
            if (blocks == null) read();
            return high;
        }
    }
}
