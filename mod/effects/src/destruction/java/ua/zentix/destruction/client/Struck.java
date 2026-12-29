package ua.zentix.destruction.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.Material;
import ua.zentix.destruction.run.Collapse;
import ua.zentix.destruction.run.Shown;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.scene.Scene;

/**
 * What the blows of a fall give besides broken blocks: dust and sound, both by the energy the blow took. New surface of broken stone goes with
 * the energy spent on it (Rittinger), so nobody has to say how a house falls: a wall knocked down floor by floor and one that drops whole
 * raise their own clouds.
 */
final class Struck {
    /** Ticks of blows given to the volume as one source: it counts every one it is given. */
    private static final int GATHERS = 4;
    /** Causes in one source, the strongest; the rest joins the nearest of them. */
    private static final int MOST = 24;
    /**
     * m² of extinction the air holds for a joule that broke something: 0.032 m²/kg after a fall of 8 m. A section of a nine-storey house then
     * leaves a cloud in which one sees 10-20 m, as in street footage of collapsed buildings; more stands for long where the wind does not reach,
     * and looks as if it rose from an empty place ({@code docs/design/matter/sources.md}, Collapse).
     */
    private static final double DUST = .032 / (9.81 * 8);
    /** Of it dust that hangs for minutes; the rest falls at about a metre a second, so a place clears once nothing falls there any more (est.). */
    private static final double FINE = .4;
    /** Air driven out from under what falls, m⁴/s a joule: a floor of 480 kg/m² that falls 8 m pushes its 8 m³ aside at half its speed (est.). */
    private static final double PUSH = 1 / 13000.;

    /** Dust of a blow leaves the place of the blow, m, and is {@link #WIDE} m wide after {@link #GROWS} s: about the speed of what fell (est.). */
    private static final double FROM = .4, WIDE = 2, GROWS = .4;

    private static final double OWN = .2;

    private final Vec3 at;
    private final long seed;
    private final List<double[]> blows = new ArrayList<>();
    private final List<BlockState> of = new ArrayList<>();
    private int ticks, given;
    /** Of all dust so far: m², and its colours by it. */
    private double all, red, blue;

    Struck(BlockPos origin) {
        at = Vec3.atLowerCornerOf(origin);
        seed = origin.asLong();
    }

    /** The blows of a tick. */
    void take(Shown s) {
        for (Collapse.Blow b : s.blows) {
            blows.add(new double[]{b.x(), b.y(), b.z(), b.joules(), b.broke()});
            of.add(Block.stateById(s.state[b.block()]));
        }
        s.blows.clear();
        // the last blows are not kept until the fall is over: that is seconds after its last piece lies
        if (ticks++ % GATHERS == 0 || s.parts.isEmpty()) give();
    }

    void give() {
        if (blows.isEmpty()) return;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < blows.size(); i++) order.add(i);
        order.sort((a, b) -> Double.compare(strong(blows.get(b)), strong(blows.get(a))));
        int n = Math.min(MOST, order.size());
        for (int i = n; i < order.size(); i++) {
            double[] b = blows.get(order.get(i)), to = null;
            double near = Double.MAX_VALUE;
            for (int k = 0; k < n; k++) {
                double[] c = blows.get(order.get(k));
                double d = (b[0] - c[0]) * (b[0] - c[0]) + (b[1] - c[1]) * (b[1] - c[1]) + (b[2] - c[2]) * (b[2] - c[2]);
                if (d < near) {
                    near = d;
                    to = c;
                }
            }
            to[3] += b[3];
            to[4] += b[4];
        }
        List<Emitter> out = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            double[] b = blows.get(order.get(k));
            BlockState s = of.get(order.get(k));
            double dust = b[4] * DUST * powder(BlockFacts.of(s).material());
            Dust own = Scene.dust(s);
            all += dust;
            red += dust * own.red();
            blue += dust * own.blue();
            if (dust > 0) out.add(Emitter.of(Amounts.matter(0, dust * FINE, dust * (1 - FINE), 0).plus(Amounts.outward(b[4] * PUSH)), 0, GROWS, 6, new Emitter.Course() {
                @Override
                public double share(double f) {
                    double r = radius(f) / WIDE;
                    return r * r * r;
                }

                @Override
                public Shape shape(double f) {
                    return Shape.ball(b[0], b[1], b[2], radius(f));
                }
            }, mixed(own), .8, seed + 31L * given + k));
        }
        order.subList(0, n).stream().sorted((a, b) -> Double.compare(blows.get(b)[3], blows.get(a)[3])).limit(3).forEach(i -> sound(of.get(i), blows.get(i)));
        given++;
        if (!out.isEmpty()) Scene.add(MatterSource.of(out), at, at.y, seed + given);
        blows.clear();
        of.clear();
    }

    /** A wall torn out by an event breaks without a sound of its own. */
    private static double strong(double[] b) {
        return Math.max(b[3], b[4]);
    }

    private static double radius(double f) {
        return FROM + (WIDE - FROM) * f;
    }

    /** What falls together is ground together: a house gives one dust, only a little of each blow's own colour is left (est.). */
    private Dust mixed(Dust own) {
        double k = OWN, m = (1 - OWN) / all;
        return new Dust("rubble", (float) (own.red() * k + red * m), (float) (own.blue() * k + blue * m), false, own.warms(), own.damp());
    }

    /** Dust of a material beside that of stone for the same energy (est.): wood splits, metal bends, cloth gives what lay in it. */
    private static double powder(Material m) {
        if (m == Material.BOARDS || m == Material.LOG || m == Material.DOOR) return .25;
        if (m == Material.GOODS) return .3;
        if (m == Material.METAL || m == Material.GLASS) return .05;
        return m.solid() ? 1 : 0;
    }

    /** Heard as far and as low as the blow is strong: 1 kJ is a block that drops, 1 MJ a floor. */
    @SuppressWarnings("deprecation") // a block that no longer stands anywhere has no place to ask by
    private void sound(BlockState s, double[] b) {
        double strong = Math.clamp(Math.log10(b[3] / 1000) / 4, 0, 1);
        if (strong < .1) return;
        Scene.sound(s.getSoundType().getBreakSound(), at.add(b[0], b[1], b[2]), 24 + 400 * strong * strong, (float) (.5 + strong), (float) (.9 - .5 * strong), 0);
    }
}
