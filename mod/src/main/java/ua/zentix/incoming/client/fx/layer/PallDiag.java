package ua.zentix.incoming.client.fx.layer;

/**
 * Diagnostics of the nuclear volume pass ({@link PallPass}) and the conventional volumes it carries, set only by the client
 * scenario's {@code dw:} steps (devtest); the defaults draw as shipped. One run switches them between shots, so one take answers
 * which pass a defect comes from. The scene bench sets {@link #heroNear}, {@link #rays} and {@link #rung} from its client
 * environment (tools/stand {@code DiagSwitches}); the mod itself reads no environment.
 */
public final class PallDiag {
    /**
     * The pall's rung: −1 as shipped (a client scenario pins the setting's rung), −2 follows the GPU budget as in play, 0 and up
     * pins that rung (never finer than the setting's), in a client scenario and in the dev client alike.
     */
    public static volatile int rung = -1;
    /** The pall rays' accumulation (fx_pall_resolve): false takes each frame's rays alone (hero-volume probes). */
    public static volatile boolean pallHistory = true;
    /**
     * Layer quads behind strike smoke: 1 the pixel's own transmittance by the share of the volumes' boxes in front (fx.fsh heroFront,
     * shipped), 0 the grid cells' mean (pall_front.glsl heroFrontThrough), 2 the two on alternate ticks of the level (A/B frames
     * one tick apart in one take).
     */
    public static volatile int heroFront = 1;
    /**
     * The pall composite's terms switched for a per-term probe (fx_pall_composite PallDiag): a sum of 4 no pall air, 16 no
     * shading of the world (the mushrooms' shadow, lamps, fireball light); 0 as shipped.
     */
    public static volatile int composite;
    /** Above 0: every conventional volume in the per-pixel ray (the all-ray reference); else the screen grid as shipped. */
    public static volatile int heroNear = -1;
    /**
     * The pall ray's terms left out for a cost split (fx_pall PallRayDiag): a sum of 1 mushroom steps, 2 the storm frame, 4 smoke
     * steps, 8 pall steps; 0 as shipped.
     */
    public static volatile int rays;
    /** Above 0: the pall rays take this many steps instead of the rung's (a cost split of a lower floor); 0 as shipped. */
    public static volatile int raySteps;

    private PallDiag() {}
}
