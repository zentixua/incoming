package ua.zentix.base.api;

import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import net.minecraft.core.Position;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import ua.zentix.base.Base;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The sole integration point for Sable flying craft (“sub-levels”), through sable-companion (MIT, bundled in the jar).
 * Without Sable, companion returns a stub: no craft, coordinates unchanged.
 * <p>
 * Layout: craft blocks live in a distant plot in the same world; their projection is rendered in the world.
 * With Sable, vanilla {@code Level.clip} already accounts for craft and returns hits in plot coordinates —
 * so it is enough to check whether the point lies in a plot and project it into the world.
 */
public final class Craft {
    private static volatile boolean broken;
    private static volatile long lastFailureLog;

    private Craft() {}

    private static SableCompanion companion() {
        return SableCompanion.INSTANCE;
    }

    /** Craft whose plot contains the point, or null. */
    @Nullable
    public static SubLevelAccess containing(Level level, Position plotPos) {
        if (broken) return null;
        try {
            return companion().getContaining(level, plotPos);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    public static boolean isInPlot(Level level, Position pos) {
        return containing(level, pos) != null;
    }

    /** World coordinates of a plot point (unchanged for a point outside a plot). */
    public static Vec3 toWorld(Level level, Vec3 pos) {
        if (broken) return pos;
        try {
            return companion().projectOutOfSubLevel(level, (Position) pos);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return pos;
        }
    }

    /** Plot point currently at world position world (for craft sub). */
    public static Vec3 toPlot(SubLevelAccess sub, Vec3 world) {
        try {
            return sub.logicalPose().transformPositionInverse(world);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return world;
        }
    }

    /**
     * A block's own frame on a craft: its plot coordinates and directions mapped to the world by the craft's current pose
     * (position, rotation, scale). Plain types only, so classes holding one load without Sable.
     */
    public interface Frame {
        /** World point of plot point {@code plot}. */
        Vec3 toWorld(Vec3 plot);

        /** World direction (unit) of plot direction {@code dir}. */
        Vec3 toWorldDirection(Vec3 dir);

        /** Plot direction (unit) of world direction {@code dir}. */
        Vec3 toPlotDirection(Vec3 dir);

        /**
         * World velocity of the craft's body at world point {@code at}, blocks/tick: its linear velocity plus its spin
         * about its centre ({@link #VELOCITY_PER_TICK} from Sable's per-second rigid-body velocity).
         */
        Vec3 velocity(Vec3 at);
    }

    /** Sable's rigid-body velocities are per second (Rapier); the mod's speeds are per tick. */
    public static final double VELOCITY_PER_TICK = 1.0 / 20;

    /**
     * Block {@code pos} has a place in the world now: off the plot grid, or in the plot of a loaded craft. A plot block
     * whose craft is not loaded has none: its coordinates are a distant corner of the world.
     */
    public static boolean located(Level level, net.minecraft.core.BlockPos pos) {
        return !inPlotGrid(level, new net.minecraft.world.level.ChunkPos(pos)) || carrying(level, pos) != null;
    }

    /** The frame of the craft carrying block {@code pos} (its plot chunk); null on the ground or while that craft is not loaded. */
    @Nullable
    public static Frame carrying(Level level, net.minecraft.core.BlockPos pos) {
        net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(pos);
        if (!inPlotGrid(level, chunk)) return null;
        SubLevelAccess sub = containing(level, chunk);
        return sub == null ? null : new Frame() {
            @Override
            public Vec3 toWorld(Vec3 plot) {
                try {
                    return sub.logicalPose().transformPosition(plot);
                } catch (RuntimeException | LinkageError e) {
                    fail(e);
                    return plot;
                }
            }

            @Override
            public Vec3 toWorldDirection(Vec3 dir) {
                try {
                    Vector3d d = sub.logicalPose().orientation().transform(new Vector3d(dir.x, dir.y, dir.z));
                    return new Vec3(d.x, d.y, d.z).normalize();
                } catch (RuntimeException | LinkageError e) {
                    fail(e);
                    return dir.normalize();
                }
            }

            @Override
            public Vec3 velocity(Vec3 at) {
                return Craft.velocity(level, sub, toPlot(sub, at)).scale(VELOCITY_PER_TICK);
            }

            @Override
            public Vec3 toPlotDirection(Vec3 dir) {
                try {
                    Vector3d d = sub.logicalPose().orientation().transformInverse(new Vector3d(dir.x, dir.y, dir.z));
                    return new Vec3(d.x, d.y, d.z).normalize();
                } catch (RuntimeException | LinkageError e) {
                    fail(e);
                    return dir.normalize();
                }
            }
        };
    }

    /** Plot blocks that craft carry at world point {@code at} now (one per craft whose bounds hold it), nearest craft first. */
    public static List<net.minecraft.core.BlockPos> plotBlocksAt(Level level, Vec3 at) {
        List<net.minecraft.core.BlockPos> out = new ArrayList<>();
        for (SubLevelAccess s : near(level, at, 0.5)) {
            net.minecraft.core.BlockPos b = net.minecraft.core.BlockPos.containing(toPlot(s, at));
            if (inPlotGrid(level, new net.minecraft.world.level.ChunkPos(b))) out.add(b);
        }
        return out;
    }

    /** World velocity of a point of the craft, given in its frame, m/s. */
    public static Vec3 velocity(Level level, SubLevelAccess sub, Vec3 plot) {
        try {
            Vector3d v = companion().getVelocity(level, sub, new Vector3d(plot.x, plot.y, plot.z), new Vector3d());
            return new Vec3(v.x, v.y, v.z);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return Vec3.ZERO;
        }
    }

    /** Whether its mod still has it: one whose last block has gone is no more. */
    public static boolean there(SubLevelAccess sub) {
        try {
            return !Body.removed(sub);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    /** What a craft's frame is at a moment: a point of it, where that lies in the world, its axes there (columns), m/s of that point, rad/s. */
    public record Pose(Vec3 point, Vec3 at, double[] axes, Vec3 speed, Vec3 spin) {
        /** How fast, in the world, what has this speed in the craft's frame at this point of it. */
        public Vec3 speed(Vec3 plot, Vec3 own) {
            Vec3 r = world(plot, 0).subtract(at), v = own;
            return new Vec3(axes[0] * v.x + axes[1] * v.y + axes[2] * v.z, axes[3] * v.x + axes[4] * v.y + axes[5] * v.z, axes[6] * v.x + axes[7] * v.y + axes[8] * v.z).add(speed).add(spin.cross(r));
        }

        /** That point of the world in the craft's frame. */
        public Vec3 own(Vec3 world) {
            Vec3 v = world.subtract(at);
            return new Vec3(axes[0] * v.x + axes[3] * v.y + axes[6] * v.z, axes[1] * v.x + axes[4] * v.y + axes[7] * v.z, axes[2] * v.x + axes[5] * v.y + axes[8] * v.z).add(point);
        }

        /** Where a point of the craft lies, {@code ahead} s later if it goes on as it does, its turning left out. */
        public Vec3 world(Vec3 plot, double ahead) {
            Vec3 p = plot.subtract(point);
            return new Vec3(axes[0] * p.x + axes[1] * p.y + axes[2] * p.z, axes[3] * p.x + axes[4] * p.y + axes[5] * p.z, axes[6] * p.x + axes[7] * p.y + axes[8] * p.z).add(at).add(speed.scale(ahead));
        }
    }

    /** {@code point}: in its frame. */
    public static Pose pose(Level level, SubLevelAccess sub, Vec3 point) {
        double[] r = {1, 0, 0, 0, 1, 0, 0, 0, 1};
        Vec3 at = point, v = velocity(level, sub, point), spin = Vec3.ZERO;
        try {
            at = sub.logicalPose().transformPosition(point);
            for (int k = 0; k < 3; k++) {
                Vector3d e = sub.logicalPose().orientation().transform(new Vector3d(k == 0 ? 1 : 0, k == 1 ? 1 : 0, k == 2 ? 1 : 0));
                r[k] = e.x;
                r[3 + k] = e.y;
                r[6 + k] = e.z;
                // the sum over three axes of axis x (spin x axis) is twice the spin
                Vec3 d = velocity(level, sub, point.add(k == 0 ? 1 : 0, k == 1 ? 1 : 0, k == 2 ? 1 : 0)).subtract(v);
                spin = spin.add(new Vec3(e.x, e.y, e.z).cross(d).scale(.5));
            }
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
        return new Pose(point, at, r, v, spin);
    }

    /** Centre of the box round a craft in the world, as of its last tick: a fast one is past it. */
    public static Vec3 center(SubLevelAccess sub) {
        try {
            Vector3d c = sub.boundingBox().center();
            return new Vec3(c.x, c.y, c.z);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return Vec3.ZERO;
        }
    }

    /** How much smaller the craft is in the world than in its plot (smallest scale axis; 1 if unavailable). */
    public static double minScale(SubLevelAccess sub) {
        try {
            var s = sub.logicalPose().scale();
            double m = Math.min(s.x(), Math.min(s.y(), s.z()));
            return m > 1e-3 ? m : 1;
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return 1;
        }
    }

    /** Box of plot cells that holds all of a craft's blocks. */
    public static BoundingBox plotBox(SubLevelAccess sub) {
        if (!broken) try {
            BoundingBox own = Body.cells(sub);
            if (own != null) return own;
        } catch (RuntimeException | LinkageError e) {
            // no answer, or a Sable that keeps it elsewhere: the way below needs its companion only
        }
        // from its box in the world: that is older than its pose, so a craft faster than a block a tick is partly out of it
        var b = sub.boundingBox().toMojang();
        double x0 = Double.POSITIVE_INFINITY, y0 = x0, z0 = x0;
        double x1 = Double.NEGATIVE_INFINITY, y1 = x1, z1 = x1;
        for (double x : new double[]{b.minX, b.maxX}) for (double y : new double[]{b.minY, b.maxY})
            for (double z : new double[]{b.minZ, b.maxZ}) {
                Vec3 p = toPlot(sub, new Vec3(x, y, z));
                x0 = Math.min(x0, p.x); y0 = Math.min(y0, p.y); z0 = Math.min(z0, p.z);
                x1 = Math.max(x1, p.x); y1 = Math.max(y1, p.y); z1 = Math.max(z1, p.z);
            }
        return BoundingBox.fromCorners(net.minecraft.core.BlockPos.containing(x0, y0, z0), net.minecraft.core.BlockPos.containing(x1, y1, z1));
    }

    /** {@code null} for the box of no blocks: its corners stand the wrong way round at the ends of the int range, and its volume overflows to 8. */
    @Nullable
    static BoundingBox box(dev.ryanhcode.sable.companion.math.BoundingBox3ic b) {
        return b.minX() > b.maxX() || b.minY() > b.maxY() || b.minZ() > b.maxZ() ? null : new BoundingBox(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
    }

    /** The cells of {@link #plotBox}. Reading them still requires ready chunks. */
    public static Iterable<net.minecraft.core.BlockPos> plotCells(SubLevelAccess sub) {
        BoundingBox b = plotBox(sub);
        return net.minecraft.core.BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
    }

    /**
     * A blow that gives the whole craft this speed, and a spin if it does not go through its centre; less if more would make it so fast
     * that it goes through walls. Server thread.
     *
     * @param plot  where it hits, in the craft's frame
     * @param speed m/s, in the craft's frame
     */
    public static void push(SubLevelAccess sub, Vec3 plot, Vec3 speed) {
        if (broken) return;
        try {
            Body.push(sub, plot, speed);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    /** Fastest a push makes a craft, m/s: Sable's bodies pass through walls beyond it (est.). */
    private static final double FASTEST = 30;

    /** Sable itself, beyond its companion: loaded only when there is a craft. */
    private static final class Body {
        /** The box Sable keeps in the craft's own frame; {@code null}: it has no blocks. */
        @Nullable
        static BoundingBox cells(SubLevelAccess sub) {
            if (!(sub instanceof dev.ryanhcode.sable.sublevel.SubLevel craft)) return null;
            return box(craft.getPlot().getBoundingBox());
        }

        static boolean removed(SubLevelAccess sub) {
            return sub instanceof dev.ryanhcode.sable.sublevel.SubLevel craft && craft.isRemoved();
        }

        static void push(SubLevelAccess sub, Vec3 plot, Vec3 speed) {
            if (!(sub instanceof dev.ryanhcode.sable.sublevel.ServerSubLevel body)) return;
            var handle = dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle.of(body);
            if (handle == null || !handle.isValid()) return;
            Vec3 blow = sub.logicalPose().transformNormal(speed);
            var flies = handle.getLinearVelocity(new org.joml.Vector3d());
            // the largest share of the blow after which it is no faster than FASTEST, or than it was: one against its flight is given whole
            double a = blow.lengthSqr(), b = flies.dot(blow.x, blow.y, blow.z), c = Math.min(0, flies.lengthSquared() - FASTEST * FASTEST);
            double left = a > 0 ? Math.min(1, (Math.sqrt(b * b - a * c) - b) / a) : 0;
            if (left > 0) handle.applyImpulseAtPoint(plot, speed.scale(left * body.getMassTracker().getMass()));
        }
    }

    /** Craft within a radius (by bounds). */
    public static List<SubLevelAccess> near(Level level, Vec3 at, double radius) {
        List<SubLevelAccess> out = new ArrayList<>();
        if (broken) return out;
        try {
            BoundingBox3d box = new BoundingBox3d(at.x - radius, at.y - radius, at.z - radius, at.x + radius, at.y + radius, at.z + radius);
            for (SubLevelAccess s : companion().getAllIntersecting(level, box)) out.add(s);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
        return out;
    }

    /**
     * Whether a craft could be in the cube ±{@code radius} around {@code at}: at least one craft's bounds overlap — or Sable
     * is installed but its integration is broken (then “yes”: better to take the vanilla path with all Sable mixins).
     */
    public static boolean mayHaveCraftNear(Level level, Vec3 at, double radius) {
        if (!ModList.get().isLoaded("sable")) return false;
        if (broken) return true;
        List<SubLevelAccess> near = near(level, at, radius);
        return broken || !near.isEmpty();
    }

    /** All craft in the world. */
    public static List<SubLevelAccess> all(Level level) {
        return near(level, Vec3.ZERO, 3.0e7);
    }

    /** Chunk in Sable's plot grid, even when the craft there is not loaded (unlike {@link #containing}). */
    public static boolean inPlotGrid(Level level, net.minecraft.world.level.ChunkPos chunk) {
        if (broken) return false;
        try {
            return companion().isInPlotGrid(level, chunk);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    /** Craft whose plot contains the chunk, or null. */
    @Nullable
    public static SubLevelAccess containing(Level level, net.minecraft.world.level.ChunkPos chunk) {
        if (broken) return null;
        try {
            return companion().getContaining(level, chunk);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    /** ID of the craft whose plot contains the chunk, or null. */
    @Nullable
    public static UUID containingId(Level level, net.minecraft.world.level.ChunkPos chunk) {
        SubLevelAccess sub = containing(level, chunk);
        return sub == null ? null : uniqueId(sub);
    }

    @Nullable
    public static UUID uniqueId(SubLevelAccess sub) {
        try {
            return sub.getUniqueId();
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    @Nullable
    public static SubLevelAccess byId(Level level, Vec3 near, UUID id) {
        for (SubLevelAccess s : near(level, near, 2048)) {
            if (id.equals(s.getUniqueId())) return s;
        }
        return null;
    }

    /** Craft name assigned by a player; null — unnamed. */
    @Nullable
    public static String name(SubLevelAccess subLevel) {
        try {
            return subLevel.getName();
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    /**
     * Sable's API does not promise stability (Sable README). If a modpack update breaks it (missing class or method —
     * {@link LinkageError}), the mod continues without craft until restart, and the reason stays in the log.
     * An exception in an individual call (the craft is splitting or already removed) affects only that call: otherwise one
     * Sable failure would switch off all craft until the game restarts.
     */
    private static void fail(Throwable e) {
        if (e instanceof LinkageError) {
            if (!broken) {
                broken = true;
                Base.LOG.error("Sable companion broke — craft are left out until restart", e);
            }
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastFailureLog > 60_000) {
            lastFailureLog = now;
            Base.LOG.warn("Sable did not answer an aircraft query (query skipped)", e);
        }
    }
}
