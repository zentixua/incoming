package ua.zentix.incoming.warhead;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.nuclear.world.BlockResponse;
import ua.zentix.incoming.registry.ModDataMaps.Penetrability;
import ua.zentix.incoming.strike.Article;
import ua.zentix.incoming.util.Terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * Where an impact-fuzed warhead goes off after its body first touches a block. The body moves on through blocks, slowed
 * by each block's material by the Young law the bunker buster uses ({@link Penetration}, data map {@code
 * incoming:penetration}: medium, S and represented thickness). The charge rides {@link Article.Charge#nose} behind the
 * tip. A nose fuze (Grad's MRV-U, {@link Article.Charge#tipFuze}) meets matter at first contact. A fuze in the warhead
 * meets matter where the charge does: the airframe ahead of it is soft (Riera's soft-missile picture: it crushes at the
 * face while the dense warhead moves on), so an element that airframe pierces by its own mass is a hole the charge passes,
 * and on one it cannot pierce it crushes and the charge closes on the face. The fuze functions {@link
 * Article.Charge#fuze} seconds after it meets matter; the charge goes off where its front is then.
 * <p>
 * One rule for every weapon and block: a cruise missile's guidance section pierces a plank roof, a window or a thin
 * concrete wall, and its charge goes off at the next obstacle inside; a Shahed's light fairing crushes on boards and its
 * charge crosses them while the fuze functions, going off just inside; a Grad rocket's nose fuze bursts it just past
 * the boards; the light, slow Lancet stops in a plank roof and goes off there; a one-brick wall stops every body and
 * its charge goes off in the wall.
 * <p>
 * A block stands for its represented material: the body spends the material's time in it and leaves through the far
 * face (the rest of the cell is that same element, not air it flies through); a point inside a block is placed
 * proportionally along its path from where the walk entered the cell, not from where the matter starts in its shape
 * (approximation: up to half a block off in a bottom slab hit from above; {@code SlabBreach} puts a charge on a surface
 * back on its face). Fluid, impenetrable and indestructible blocks (bedrock, obsidian, as for the wave), unready chunks
 * and the world edge stop the nose where they begin. Airframe noses crush rather than pierce: bodies without a
 * penetrator use Young's flat-nose coefficient.
 */
public final class ContactPath {
    /** Cells walked at most: a missile's nose crossing a roof, a room and a floor before its charge meets the ground. */
    static final int MAX_CELLS = 64;
    /**
     * Least share of its speed the airframe ahead of the charge keeps on the far side of what it pierced (est.): a slower one is a
     * wreck the charge runs into at once, so it counts as crushed. A missile's comes through a 0.2 m concrete wall with a third,
     * through a wall one brick thick (0.25 m) with a quarter.
     */
    private static final double THROUGH = .28;

    private ContactPath() {}

    /** Body of a striking article: its penetrator nose, otherwise flat ({@link Penetration#ogive} of 0.25 calibers, N = 0.56). */
    public static Penetration.Body body(Article a) {
        if (a.penetrator() != null) return Penetration.body(a);
        return new Penetration.Body(a.dryMass(), a.diameter(), a.length(), Penetration.ogive(0.25), a.cda());
    }

    /**
     * The airframe ahead of a charge fuzed in the warhead, as a body of its own: the article's dry mass shared along its
     * length (est.: the airframe ahead of the charge, a fairing, a seeker or a guidance section, is lighter than the
     * average, so this is an upper bound), its diameter, a flat nose.
     */
    public static Penetration.Body noseBody(Article a) {
        double nose = a.warhead() == null ? 0 : a.warhead().nose();
        return new Penetration.Body(a.dryMass() * nose / a.length(), a.diameter(), nose, Penetration.ogive(0.25), a.cda());
    }

    /**
     * Where the charge goes off and the blocks the nose pierced on the way (its hole: they break with the explosion).
     */
    public record Burst(Vec3 at, List<BlockPos> holed) {}

    /**
     * Burst of {@code weapon}'s warhead whose body touched a block at {@code contact} (world) heading {@code dir}, at the
     * article's real impact speed (game approach speeds are not physical; at the target everything is real): the one
     * entry for projectiles, commands and tests. A craft hull is no world block, and an article without impact data has
     * no fuze path: both burst where they touched.
     */
    public static Burst burst(ServerLevel level, ua.zentix.incoming.strike.WeaponType weapon, Vec3 contact, Vec3 dir) {
        var spec = weapon.spec();
        Article article = spec.striker().article();
        if (article.impact() == null || !ua.zentix.base.api.Craft.near(level, contact, 1).isEmpty()) return new Burst(contact, List.of());
        return burst(level, article, spec.fuze(), contact, dir, article.impact().speed());
    }

    /**
     * Burst of {@code article}'s warhead (fuze time {@code fuze} s) whose body touched a block at {@code contact}
     * heading {@code dir} at {@code speed} m/s; at {@code contact} itself when the fuze is instant.
     */
    public static Burst burst(ServerLevel level, Article article, double fuze, Vec3 contact, Vec3 dir, double speed) {
        Article.Charge charge = article.warhead();
        if (!(fuze > 0) || !(speed > 0) || charge == null) return new Burst(contact, List.of());
        Vec3 d = dir.normalize();
        LevelCells cells = new LevelCells(level, contact, d);
        Plan plan = plan(body(article), charge.tipFuze() ? null : noseBody(article), speed, fuze, charge.nose(), charge.tipFuze(), cells);
        List<BlockPos> holed = new ArrayList<>();
        for (int i : plan.holed()) holed.add(cells.pos.get(i));
        return new Burst(cells.at(plan.burst()), List.copyOf(holed));
    }

    /**
     * One cell along the nose's path.
     *
     * @param world length of the path inside the cell in the world, m
     * @param real represented material on that path, m (0: air)
     * @param kind medium of the material (null for air)
     * @param s penetrability of the material
     */
    record Cell(double world, double real, @Nullable Penetration.Kind kind, double s) {
        static Cell air(double world) {
            return new Cell(world, 0, null, 0);
        }
    }

    /** Cells along the path in order; null where the path ends (the nose stops at the cell's start). */
    interface Cells {
        @Nullable Cell next();
    }

    /**
     * Where along the path the charge goes off.
     *
     * @param burst its front, in real metres from the first contact (negative: before it, in the air the body came
     * through)
     * @param holed indices of the material cells the nose crossed whole before the burst
     */
    record Plan(Point burst, List<Integer> holed) {}

    /** A path point: in cell {@code cell} (-1 before the first), at share {@code share} of that cell's world length; {@code real} metres from contact. */
    record Point(int cell, double share, double real) {}

    /** One walked cell with its nose times. */
    private record Seg(double s0, double s1, double t0, double t1, double v0, double v1, double real) {
        /** Nose position at time {@code t} inside this cell (constant deceleration, Young's layer law). */
        double at(double t) {
            double dt = Math.max(0, Math.min(t, t1) - t0);
            double a = s1 > s0 ? (v0 * v0 - v1 * v1) / (2 * (s1 - s0)) : 0;
            return Math.min(s1, s0 + v0 * dt - 0.5 * a * dt * dt);
        }
    }

    /**
     * The fuze path of a body ({@code body}, {@code speed} m/s at contact) whose charge front rides {@code nose} m behind
     * its tip and whose fuze functions {@code fuze} s after it meets matter, over {@code cells}. Minecraft-free.
     * <p>
     * A nose fuze ({@code tip}) sits in a rigid nose: it meets matter at first contact, and the charge stays {@code nose}
     * behind the tip. Otherwise the airframe ahead of the charge ({@code noseBody}) is soft: an element it pierces by its
     * own mass (Young) is a hole the charge passes; on one it cannot pierce it crushes, the charge closes on the face at
     * the body's speed and its fuze meets matter there. From then on the charge leads, and the whole body moves on by Young.
     */
    static Plan plan(Penetration.Body body, @Nullable Penetration.Body noseBody, double speed, double fuze, double nose, boolean tip, Cells cells) {
        Penetration.Run run = new Penetration.Run(body, speed);
        List<Seg> segs = new ArrayList<>();
        List<Boolean> pierced = new ArrayList<>();
        // cells read so far (a null ends the path): an element is judged whole before the nose enters it
        List<Cell> read = new ArrayList<>();
        double s = 0, t = 0, offset = nose;
        double trigger = Double.NaN;
        // when the charge reached the last element the nose pierced: a fuze that meets nothing behind it functions there
        double piercedAt = Double.NaN;
        boolean hole = false, inElement = false, cut = false;
        for (int i = 0; i < MAX_CELLS && !(trigger + fuze <= t); i++) {
            Cell c = cell(cells, read, i);
            double v = run.speed();
            if (c == null || c.kind() == Penetration.Kind.STOP) {
                cut = true;
                break;
            }
            if (c.real() > 0) {
                if (!inElement) {
                    inElement = true;
                    hole = false;
                    if (Double.isNaN(trigger)) {
                        if (tip) trigger = t;
                        else if (noseBody != null && pierces(noseBody, v, offset, cells, read, i)) {
                            hole = true;
                            piercedAt = t + offset / v;
                        }
                        else {
                            // the airframe ahead of the charge crushes on the face; the charge closes on it at the body's speed
                            t += offset / v;
                            offset = 0;
                            trigger = t;
                        }
                    }
                }
                double went = run.through(c.kind(), c.s(), c.real());
                double vb = run.speed();
                double dt = went > 0 ? 2 * went / (v + vb) : 0;
                segs.add(new Seg(s, s + went, t, t + dt, v, vb, c.real()));
                pierced.add(hole);
                s += went;
                t += dt;
                if (run.stopped()) break;
            } else {
                inElement = false;
                run.gap();
                double w = Math.max(0, c.world());
                segs.add(new Seg(s, s + w, t, t + w / v, v, v, 0));
                pierced.add(false);
                s += w;
                t += w / v;
            }
        }
        if (Double.isNaN(trigger) && !cut && !Double.isNaN(piercedAt)) {
            // only air behind the last element the nose pierced as far as the path is read: the fuze functions on that
            // element (a burst there, never in mid-air at the end of the read path)
            trigger = piercedAt;
        } else if (Double.isNaN(trigger)) {
            // the path ended (fluid, an unbreakable block, the ready world's edge) before the charge met matter: it closes
            // on where the nose ended
            t += offset / Math.max(1e-9, run.speed() > 0 ? run.speed() : speed);
            offset = 0;
            trigger = t;
        }
        double tb = trigger + fuze;
        double front = noseAt(segs, tb, s) - offset;
        List<Integer> holed = new ArrayList<>();
        for (int i = 0; i < segs.size(); i++) {
            Seg g = segs.get(i);
            boolean crossed = g.s1() - g.s0() >= g.real() - 1e-9;
            if (g.real() > 0 && crossed && (pierced.get(i) || g.t1() <= tb)) holed.add(i);
        }
        return new Plan(point(segs, front), List.copyOf(holed));
    }

    /** Cell {@code i} of the path, read on demand; null past its end. */
    private static @Nullable Cell cell(Cells cells, List<Cell> read, int i) {
        while (read.size() <= i) {
            if (!read.isEmpty() && read.getLast() == null) return null;
            read.add(cells.next());
        }
        return read.get(i);
    }

    /**
     * Whether the airframe ahead of the charge ({@code noseBody} at {@code v} m/s, {@code offset} m long) pierces the
     * element of material cells starting at cell {@code from}: the whole element is no thicker than the nose, the nose's
     * own Young run (one layer law over the element's cells) crosses it with {@link #THROUGH} of its speed left, and air follows it.
     */
    private static boolean pierces(Penetration.Body noseBody, double v, double offset, Cells cells, List<Cell> read, int from) {
        Penetration.Run nose = new Penetration.Run(noseBody, v);
        double thick = 0;
        for (int j = from; j < from + MAX_CELLS; j++) {
            Cell c = cell(cells, read, j);
            if (c == null || c.kind() == Penetration.Kind.STOP) return false;
            if (c.real() <= 0) return nose.speed() >= THROUGH * v;
            thick += c.real();
            if (thick > offset || nose.through(c.kind(), c.s(), c.real()) < c.real() || nose.stopped()) return false;
        }
        return false;
    }

    private static double noseAt(List<Seg> segs, double t, double end) {
        for (Seg g : segs) if (t <= g.t1()) return g.at(t);
        return end;
    }

    private static Point point(List<Seg> segs, double s) {
        if (s < 0 || segs.isEmpty()) return new Point(-1, 0, s);
        for (int i = 0; i < segs.size(); i++) {
            Seg g = segs.get(i);
            double len = g.real() > 0 ? g.real() : g.s1() - g.s0();
            if (s <= g.s1() || i == segs.size() - 1) return new Point(i, len > 0 ? Math.min(1, Math.max(0, (s - g.s0()) / len)) : 0, s);
        }
        throw new IllegalStateException();
    }

    /** The level's cells along a ray from the contact point. */
    private static final class LevelCells implements Cells {
        private final ServerLevel level;
        private final Vec3 contact, dir;
        private Vec3 at;
        final List<BlockPos> pos = new ArrayList<>();
        private final List<Vec3> starts = new ArrayList<>();
        private final List<Double> lengths = new ArrayList<>();

        LevelCells(ServerLevel level, Vec3 contact, Vec3 dir) {
            this.level = level;
            this.contact = contact;
            this.dir = dir;
            this.at = contact;
        }

        @Override
        public @Nullable Cell next() {
            BlockPos b = BlockPos.containing(at.add(dir.scale(1e-4)));
            if (!level.isInWorldBounds(b) || !Terrain.ready(level, b)) return null;
            BlockState state = level.getBlockState(b);
            if (!state.getFluidState().isEmpty()) return null;
            double len = Math.max(1e-4, SlabBreach.exit(b, at, dir).distanceTo(at));
            VoxelShape shape = state.getCollisionShape(level, b);
            double matter = MaterialPath.inside(shape, b, at, dir, len);
            Cell cell;
            if (matter > 0) {
                Penetrability m = Penetrability.of(state);
                if (m.kind() == Penetration.Kind.STOP || m.kind() == Penetration.Kind.FLUID
                        || BlockResponse.of(state).kind() == BlockResponse.Kind.NONE) return null;
                cell = new Cell(len, matter * m.thickness(), m.kind(), m.s());
            } else {
                cell = Cell.air(len);
            }
            pos.add(b.immutable());
            starts.add(at);
            lengths.add(len);
            at = at.add(dir.scale(len));
            return cell;
        }

        /** World position of a plan point. */
        Vec3 at(Point p) {
            if (p.cell() < 0) return contact.add(dir.scale(p.real()));
            return starts.get(p.cell()).add(dir.scale(lengths.get(p.cell()) * p.share()));
        }
    }
}
