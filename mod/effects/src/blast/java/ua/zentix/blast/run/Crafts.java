package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Craft;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Wave;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Opening;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;

/**
 * Craft round a charge. Each is a small world of its own, turned and far away: the same laws run once more over its blocks, with
 * the charge brought into its frame and as strong as the world let through to it. What it loses goes at once, and Sable makes of the rest what it will:
 * destruction's falls are for what stands on the ground.
 */
final class Crafts {
    /** A charge this near a block of the hull lies on it, m. */
    private static final double TOUCHES = .35;
    /** Cells of its bounds looked through for its mass, at most: a larger craft is hurt all the same, but hardly moves. */
    private static final int WEIGHED = 200_000;

    private static final class Hull {
        final Body body;
        final UUID id;
        final BlockWindow window;
        final BoundingBox box;
        /** Its bounds in the world; a place of the world and the world's axes, in its frame. */
        final AABB bounds;
        final Vec3 from, to, ex, ey, ez;
        /** What the body went through on its way that is the craft's. */
        final List<BlockPos> pierced;
        final Craft.Pose pose;
        final Blast blast = new Blast();
        /** The charge, in its frame. */
        Vec3 at = Vec3.ZERO;
        Vec3 push = Vec3.ZERO, pushed = Vec3.ZERO;

        Hull(ServerLevel level, Body body, Vec3 from, List<BlockPos> pierced) {
            this.body = body;
            id = body.id();
            window = body.window(level);
            box = body.box();
            // the places of one that is no land of the game's are nobody else's
            this.pierced = body instanceof Body.Flying ? pierced.stream().filter(box::isInside).toList() : List.of();
            this.from = from;
            pose = Bursts.on ? body.pose(level, new Vec3(box.minX() + .5 * box.getXSpan(), box.minY() + .5 * box.getYSpan(), box.minZ() + .5 * box.getZSpan())) : null;
            bounds = body.bounds();
            to = body.own(from);
            ex = body.own(from.add(1, 0, 0)).subtract(to);
            ey = body.own(from.add(0, 1, 0)).subtract(to);
            ez = body.own(from.add(0, 0, 1)).subtract(to);
        }

        Vec3 turned(Vec3 v) {
            return ex.scale(v.x).add(ey.scale(v.y)).add(ez.scale(v.z));
        }

        /** Share of a wave that gets to it: what stands between is the world's business. */
        double share(Blast b) {
            return b.wave.shareAt(Mth.clamp(b.x, bounds.minX, bounds.maxX), Mth.clamp(b.y, bounds.minY, bounds.maxY), Mth.clamp(b.z, bounds.minZ, bounds.maxZ));
        }
    }

    private final List<Hull> hulls = new ArrayList<>();
    private final double crater;
    private final ServerLevel level;
    /** They are looked at when the charge goes off. */
    private final long born = System.nanoTime();

    private Crafts(ServerLevel level, double crater) {
        this.level = level;
        this.crater = crater;
    }

    /** Whether {@link #go} has said all there is. */
    boolean answered() {
        return aboard == null;
    }

    /** As far as a craft is looked for round a charge, blocks. */
    static double reach(double kg) {
        return Math.min(Wave.FURTHEST, Wave.reach(1.8 * kg));
    }

    /** Server thread. Null: none near, as almost always. */
    static @Nullable Crafts round(ServerLevel level, Vec3 at, double kg, List<BlockPos> pierced, double crater) {
        double reach = reach(kg);
        Crafts out = null;
        // today's way knows Sable's alone
        for (Body body : Bursts.on ? Body.near(level, at, reach) : Body.Flying.near(level, at, reach)) {
            if (out == null) out = new Crafts(level, crater);
            out.hulls.add(new Hull(level, body, at, pierced));
        }
        return out;
    }

    /** What the laws do to each; any thread, once the charge has been counted over the world. {@code cells}: the world's; {@code way}: the body came by it. */
    void count(Blast world, Cells cells, Vec3 way) {
        ask(world, cells, way, true);
    }

    /** The same before it comes: nothing goes, and {@link #aboard} is to be kept for the burst. False: that was asked already. */
    boolean ask(Blast world, Cells cells, Vec3 way) {
        return ask(world, cells, way, false);
    }

    private boolean ask(Blast world, Cells cells, Vec3 way, boolean comes) {
        // under water nothing reaches them
        if (Bursts.on && world.working <= 0) return false;
        if (Bursts.on && world.out <= Aboard.MOST) {
            // in a hangar under the ground it is the blast in there
            Blast at = world.inside instanceof Blast in && hulls.stream().anyMatch(h -> within(h, in) > within(h, world)) ? in : world;
            List<Aboard.Hull> now = hulls.stream().map(h -> {
                Cells own = (x, y, z) -> h.box.isInside(x, y, z) && !h.pierced.contains(new BlockPos(x, y, z)) ? Matter.of(h.window.at(x, y, z)) : Stuff.AIR;
                h.at = h.to.add(h.turned(new Vec3(at.x, at.y, at.z).subtract(h.from)));
                List<BlockPos> gone = new ArrayList<>(h.pierced);
                // what it lies on it cuts by touch; front and gas find that open
                Direction into = touches(own, h.at, h.turned(way));
                if (into != null) {
                    Removals cut = new Removals();
                    Opening.contact(own, h.at.x, h.at.y, h.at.z, into.getStepX(), into.getStepY(), into.getStepZ(), 0, at.out, crater, cut);
                    for (int i = 0; i < cut.size; i++) gone.add(new BlockPos(cut.x[i], cut.y[i], cut.z[i]));
                }
                return new Aboard.Hull(h.body, h.id, h.window, h.box, h.pose, gone, BlockPos.containing(h.at));
            }).toList();
            for (Aboard a : early) if (a.same(now, at.out) && (!comes || a.claim(now))) {
                if (comes) aboard = a;
                return false;
            }
            aboard = new Aboard(level, now, cells, at);
            // what is asked for before it comes is asked alone
            if (!comes) aboard.alone();
            return true;
        }
        if (comes) count(world, way);
        return false;
    }
    private volatile @Nullable Aboard aboard;
    /** What was asked about these bursts before they came. */
    List<Aboard> early = List.of();

    /** Whether any of them is in or by one of these blocks of the world. */
    boolean in(List<int[]> built) {
        for (Hull h : hulls) {
            AABB b = h.bounds.inflate(Question.NEAR);
            for (int[] p : built) if (b.contains(p[0] + .5, p[1] + .5, p[2] + .5)) return true;
        }
        return false;
    }

    /** For a burst that is still to come: what this has begun, for {@link #early} of the burst itself; null: it was begun before, or there is nothing to ask. */
    @Nullable Aboard aboard() {
        return aboard;
    }

    /** kg that get to it from there. */
    private static double within(Hull h, Blast b) {
        double share = h.share(b);
        return b.working * share * share * share;
    }

    private void count(Blast world, Vec3 way) {
        for (Hull h : hulls) {
            // in a hangar under the ground it is the blast in there
            double kg = within(h, world);
            Vec3 at = new Vec3(world.x, world.y, world.z);
            if (world.inside instanceof Blast in) {
                double more = within(h, in);
                if (more > kg) {
                    kg = more;
                    at = new Vec3(in.x, in.y, in.z);
                }
            }
            if (!(kg > .1)) continue;
            h.at = h.to.add(h.turned(at.subtract(h.from)));
            Cells cells = (x, y, z) -> h.box.isInside(x, y, z) && !h.pierced.contains(new BlockPos(x, y, z)) ? Matter.of(h.window.at(x, y, z)) : Stuff.AIR;
            Direction into = touches(cells, h.at, h.turned(way));
            if (into == null) h.blast.run(cells, h.at.x, h.at.y, h.at.z, kg, 0, 0, 0, crater);
            else h.blast.run(cells, h.at.x, h.at.y, h.at.z, kg, into.getStepX(), into.getStepY(), into.getStepZ(), crater);
            if ((long) h.box.getXSpan() * h.box.getYSpan() * h.box.getZSpan() <= WEIGHED) push(h, cells);
            h.blast.free();
        }
    }

    /** The way into the face the charge lies on: the side it flew at if that one touches, else the first of them. Null: it hangs in the air. */
    private static @Nullable Direction touches(Cells cells, Vec3 at, Vec3 way) {
        Direction best = null;
        double most = -2;
        for (Direction d : Direction.values()) {
            Vec3 n = Vec3.atLowerCornerOf(d.getNormal()), p = at.add(n.scale(TOUCHES));
            if (!cells.at(Mth.floor(p.x), Mth.floor(p.y), Mth.floor(p.z)).solid()) continue;
            double along = n.dot(way);
            if (along > most) {
                most = along;
                best = d;
            }
        }
        return best;
    }

    /** The wave presses on every face it sees; twice its impulse, as a wall turns it back (est.). */
    private static void push(Hull h, Cells cells) {
        double mass = 0, all = 0, fx = 0, fy = 0, fz = 0, px = 0, py = 0, pz = 0;
        for (BlockPos p : BlockPos.betweenClosed(h.box.minX(), h.box.minY(), h.box.minZ(), h.box.maxX(), h.box.maxY(), h.box.maxZ())) {
            Stuff s = cells.at(p.getX(), p.getY(), p.getZ());
            if (!s.solid()) continue;
            mass += s.mass();
            Vec3 from = h.at.subtract(p.getX() + .5, p.getY() + .5, p.getZ() + .5);
            double far = Math.max(.5, from.length());
            for (Direction d : Direction.values()) {
                double cos = (from.x * d.getStepX() + from.y * d.getStepY() + from.z * d.getStepZ()) / far;
                int x = p.getX() + d.getStepX(), y = p.getY() + d.getStepY(), z = p.getZ() + d.getStepZ();
                if (cos <= 0 || cells.at(x, y, z).solid()) continue;
                double i = 2 * cos * h.blast.wave.impulseAt(x + .5, y + .5, z + .5);
                fx -= i * d.getStepX();
                fy -= i * d.getStepY();
                fz -= i * d.getStepZ();
                all += i;
                px += i * (p.getX() + .5);
                py += i * (p.getY() + .5);
                pz += i * (p.getZ() + .5);
            }
        }
        if (!(all > 0) || !(mass > 0)) return;
        Vec3 v = new Vec3(fx / mass, fy / mass, fz / mass);
        h.push = v;
        h.pushed = new Vec3(px / all, py / all, pz / all);
    }

    /** Into the world; server thread. An explosion of the game has pushed them already, by Sable's own hand. */
    void go(ServerLevel level, Blasts.Waiting w, @Nullable Map<Blasts.Waiting, Aboard> built, List<BooleanSupplier> later, Gases gases) {
        if (aboard != null) {
            aboard.at(born);
            if (built != null) built.put(w, aboard);
            else aboard.alone();
            later.add(() -> {
                if (!aboard.step(level, w)) return false;
                gases.hulls(w, w.breaks() ? aboard.went() : Map.of());
                return true;
            });
            return;
        }
        Map<UUID, Map<BlockPos, Double>> went = new HashMap<>();
        for (Hull h : hulls) {
            Map<BlockPos, Double> m = went.computeIfAbsent(h.id, k -> new HashMap<>());
            for (int i = 0; i < h.blast.size; i++) m.put(BlockPos.of(h.blast.place[i]), (double) h.blast.seconds[i]);
        }
        gases.hulls(w, w.breaks() ? went : Map.of());
        for (Hull h : hulls) {
            if (w.order() != null && h.push.lengthSqr() > 1e-6) h.body.push(h.pushed, h.push);
            if (!w.breaks()) continue;
            Set<BlockPos> all = new LinkedHashSet<>(h.pierced);
            for (int i = 0; i < h.blast.size; i++) all.add(BlockPos.of(h.blast.place[i]));
            // chunks closed to the explosion: the craft's own, and those it is over
            List<BlockPos> blocks = new ArrayList<>(all);
            blocks.removeIf(p -> level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null || w.shut().contains(ChunkPos.asLong(p)) || w.shut().contains(ChunkPos.asLong(BlockPos.containing(Craft.toWorld(level, Vec3.atCenterOf(p))))));
            if (blocks.isEmpty()) continue;
            w.author().spare(level, blocks);
            BlockWriter.of(level, w.cause()).explodedOn(h.id, h.window, blocks, w.x());
        }
    }
}
