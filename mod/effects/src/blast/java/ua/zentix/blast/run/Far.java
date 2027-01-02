package ua.zentix.blast.run;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Load;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.blast.law.Blast;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * The wave beyond the blocks it was followed through: open again behind what it went round, as strong as what came out. It ends where no pane breaks any
 * more, by the law of glass and by nothing else: of 100 kg on the ground the middling pane goes up to some 120 m, of 96 t to 1.7 km.
 *
 * @param near the wave itself has broken all it could up to here, m; 0 where it may break nothing: panes go by the shatter rule alone
 */
record Far(Vec3 middle, double kg, double near, double reach) implements Load.Field {
    /** Weaker panes than the one asked, and the reflection at a wall on both sides (est.). */
    private static final double WEAKER = 1.3;
    private static final Stuff PANE = Stuff.of(Material.GLASS, 1);
    private static final Cells ONE = (x, y, z) -> (x | y | z) == 0 ? PANE : Stuff.AIR;

    /** Null: nothing breaks out there. {@code from}: up to here another law has said which panes go. */
    static @Nullable Far of(Vec3 at, Blast blast, boolean breaks, double from) {
        double kg = blast.wave.beyond();
        if (!(kg > .5)) return null;
        double near = blast.wave.radius(), reach = Math.max(near, from);
        if (!breaks) near = 0;
        else near = Math.max(near, from);
        while (Break.breaks(Break.ask(ONE, 0, 0, 0, WEAKER * Shock.peak(reach, kg), WEAKER * Shock.impulse(reach, kg), 1, 0, 0))) reach *= 1.05;
        return reach > near ? new Far(at, kg, near, reach) : null;
    }

    @Override
    public boolean at(double x, double y, double z, double[] out) {
        double d = Math.max(.5, Math.sqrt(middle.distanceToSqr(x, y, z)));
        if (d <= near || d > reach) return false;
        out[0] = Shock.peak(d, kg);
        out[1] = Shock.impulse(d, kg);
        out[2] = d / Shock.SOUND;
        return true;
    }
}
