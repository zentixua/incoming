package ua.zentix.incoming.warhead;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import ua.zentix.incoming.nuclear.world.BlockResponse;
import ua.zentix.incoming.registry.ModDataMaps.Penetrability;
import ua.zentix.incoming.strike.Article;
import ua.zentix.incoming.util.Terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * Where an impact-fuzed warhead goes off after its body first touches a block: the fuze functions {@link
 * Article.Charge#fuze} seconds after that contact, and meanwhile the body moves on through blocks, slowed by each
 * block's material by the Young law the bunker buster uses ({@link Penetration}, data map {@code incoming:penetration}:
 * medium, S and represented thickness). The charge goes off where the fuze time runs out or where the body stops,
 * whichever comes first. One rule for every weapon and every block: a plank roof (0.04 m of boards) lets a Shahed, a
 * Grad rocket or a cruise missile into the room behind it, and so does a window (0.008 m of glazing); the lighter,
 * slower Lancet goes off in a plank roof; a masonry or concrete wall stops every body inside the wall.
 * <p>
 * A block stands for its represented material: the body spends the material's time in it and leaves through the
 * far face (the rest of the cell is that same element, not air it flies through); the point of a burst inside a
 * block is placed proportionally along its path from where the walk entered the cell, not from where the matter starts
 * in its shape (approximation: up to half a block off in a bottom slab hit from above; {@code SlabBreach} puts a charge
 * on a surface back on its face). Fluid, impenetrable and indestructible blocks (bedrock, obsidian, as for the wave), unready chunks and the world edge end
 * the path where they begin. Airframe noses crush rather than pierce: bodies without a penetrator use Young's
 * flat-nose coefficient (est.).
 */
public final class ContactPath {
    /** Cells walked at most: the longest fuze path (missile, 2.5 m) crosses a few. */
    private static final int MAX_CELLS = 32;

    private ContactPath() {}

    /** Body of a striking article: its penetrator nose, otherwise flat ({@link Penetration#ogive} of 0.25 calibers, N = 0.56). */
    public static Penetration.Body body(Article a) {
        if (a.penetrator() != null) return Penetration.body(a);
        return new Penetration.Body(a.dryMass(), a.diameter(), a.length(), Penetration.ogive(0.25), a.cda());
    }

    /**
     * Where the charge goes off and the blocks the body punched through on the way (its hole: they break with the
     * explosion).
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
        if (article.impact() == null || !ua.zentix.incoming.compat.SubLevels.near(level, contact, 1).isEmpty()) return new Burst(contact, List.of());
        return burst(level, article, spec.fuze(), contact, dir, article.impact().speed());
    }

    /**
     * Burst of {@code article}'s warhead (fuze time {@code fuze} s) whose body touched a block at {@code contact}
     * heading {@code dir} at {@code speed} m/s; at {@code contact} itself when the fuze is instant.
     */
    public static Burst burst(ServerLevel level, Article article, double fuze, Vec3 contact, Vec3 dir, double speed) {
        if (!(fuze > 0) || !(speed > 0)) return new Burst(contact, List.of());
        List<BlockPos> holed = new ArrayList<>();
        Vec3 at = walk(level, body(article), fuze, contact, dir.normalize(), speed, holed);
        return new Burst(at, List.copyOf(holed));
    }

    static Vec3 walk(ServerLevel level, Penetration.Body body, double fuze, Vec3 contact, Vec3 dir, double speed, List<BlockPos> holed) {
        Penetration.Run run = new Penetration.Run(body, speed);
        double left = fuze;
        Vec3 at = contact;
        for (int i = 0; i < MAX_CELLS; i++) {
            BlockPos b = BlockPos.containing(at.add(dir.scale(1e-4)));
            if (!level.isInWorldBounds(b) || !Terrain.ready(level, b)) return at;
            BlockState state = level.getBlockState(b);
            if (!state.getFluidState().isEmpty()) return at;
            double len = Math.max(1e-4, SlabBreach.exit(b, at, dir).distanceTo(at));
            VoxelShape shape = state.getCollisionShape(level, b);
            double matter = MaterialPath.inside(shape, b, at, dir, len);
            if (matter > 0) {
                Penetrability m = Penetrability.of(state);
                if (m.kind() == Penetration.Kind.STOP || m.kind() == Penetration.Kind.FLUID
                        || BlockResponse.of(state).kind() == BlockResponse.Kind.NONE) return at;
                double va = run.speed();
                double went = run.through(m.kind(), m.s(), matter * m.thickness());
                double vb = run.speed();
                // Constant deceleration inside the layer (Young's layer law): time to cross is 2·x / (va + vb).
                double dt = went > 0 ? 2 * went / (va + vb) : 0;
                if (dt >= left) {
                    double a = went > 0 ? (va * va - vb * vb) / (2 * went) : 0;
                    double x = Math.min(went, va * left - 0.5 * a * left * left);
                    return at.add(dir.scale(Math.max(0, x) / m.thickness()));
                }
                left -= dt;
                if (run.stopped()) return at.add(dir.scale(went / m.thickness()));
                holed.add(b);
                at = at.add(dir.scale(len));
                continue;
            }
            run.gap();
            double v = run.speed();
            if (len / v >= left) return at.add(dir.scale(v * left));
            left -= len / v;
            at = at.add(dir.scale(len));
        }
        return at;
    }
}
