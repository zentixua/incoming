package ua.zentix.explosions;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.level.Explosion;
import ua.zentix.blast.run.Takeover;

/** Point Blank's explosions, between its two mixins: the server's thread counts one and tells of it in one call. */
public final class PointBlank {
    private static boolean shown;

    private PointBlank() {}

    /** Its author lets no cat come to harm. */
    static boolean spares(Explosion x, Entity body) {
        return (body instanceof Cat || body instanceof Ocelot) && x.getClass().getName().equals("com.vicmatskiv.pointblank.explosion.CustomExplosion");
    }

    /** Asked before every explosion of it. */
    public static boolean takes(Explosion x) {
        shown = false;
        return x.radius() > 0 && WorldExplosions.ours(x);
    }

    /** Told after every one, for another may have gone off inside it. */
    public static void gone(Explosion x) { shown = Takeover.took(x); }

    /** The last one is shown by us. */
    public static boolean shown() { return shown; }
}
