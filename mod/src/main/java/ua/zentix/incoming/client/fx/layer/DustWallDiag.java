package ua.zentix.incoming.client.fx.layer;

/**
 * Switches of the dust wave's and the pall's passes for the repository's own client scenarios ({@code src/devtest}) and scene
 * bench ({@code tools/stand}), neither of which is in the mod's jar: one run draws the same scene with a pass on and off, so a
 * take answers which pass a defect comes from. Nothing in the jar but {@code FarBlasts.scenarioHeroProbe}, itself called only
 * by the scenarios, writes these fields, no setting, property or environment variable reaches them, and the values here are
 * what every player sees.
 */
public final class DustWallDiag {
    /**
     * True: frames are not real-time (a client scenario), so the pall's detail follows the setting instead of the GPU budget,
     * unless {@link #rung} says otherwise.
     */
    public static volatile boolean pinned;
    /**
     * The pall's rung: −1 as shipped (a {@link #pinned} scenario holds the setting's rung), −2 follows the GPU budget as in play,
     * 0 and up pins that rung (never finer than the setting's), in a client scenario and in the dev client alike.
     */
    public static volatile int rung = -1;
    /** False: every frame's march is resolved without the history. */
    public static volatile boolean history = true;
    /** The pall rays' accumulation (fx_pall_resolve): false takes each frame's rays alone (hero-volume probes). */
    public static volatile boolean pallHistory = true;
    /** False: every march pixel is traced every frame (no interleaved rays). */
    public static volatile boolean interleave = true;
    /** True: the march's per-frame offsets (ray within its pixel, sample offset along it) stay at frame 0's. */
    public static volatile boolean freeze;
    /** True: the dust wave's sources keep the age they had when it was set (a still wave; everything else runs on). */
    public static volatile boolean freezeAge;
    /** False: the march reads flat ground (no terrain relief), all soil (no material tiles), all open air (no window). */
    public static volatile boolean terrain = true, material = true, openAir = true;
    /** The resolve's clamp width in standard deviations (0: shipped); reprojection false: each pixel's own history (a still eye). */
    public static volatile float clampWidth;
    public static volatile boolean reprojection = true;
    /** div > 0: the march at this divisor. */
    public static volatile int div;
    /** k ≥ 0: the march writes every ray's k-th occupied sample's terms instead of the picture (−1: the picture). */
    public static volatile int probe = -1;
    /** Above 0: the client scenario turns {@link #freezeAge} on once the front is this many blocks from the camera. */
    public static volatile float freezeAt = -1;
    /** False: the march splits its intervals at a clear gap alone, never at the profile's bend (dustwall.glsl dwKnot). */
    public static volatile boolean split = true;
    /** False: layer quads and source probes read no dust in front of them (pall_front.glsl dustWallThrough). */
    public static volatile boolean frontDust = true;
    /**
     * Layer quads behind strike smoke: 1 the pixel's own transmittance by the share of the volumes' boxes in front (fx.fsh heroFront,
     * shipped), 0 the grid cells' mean (pall_front.glsl heroFrontThrough), 2 the two on alternate ticks of the level (A/B frames
     * one tick apart in one take).
     */
    public static volatile int heroFront = 1;
    /**
     * The pall composite's terms switched for a per-term probe (fx_pall_composite PallDiag): a sum of 1 no wall foreground, 2
     * the wall in front of all the pall's air, 4 no pall air, 8 no dust, 16 no shading of the world (the pall's and mushrooms'
     * shadow, lamps, fireball light); 0 as shipped.
     */
    public static volatile int composite;
    /** Diagnostics: above 0, every conventional volume in the per-pixel ray (the all-ray reference); else the screen grid as shipped. */
    public static volatile int heroNear = -1;

    /**
     * The pall ray's terms left out for a cost split (fx_pall / fx_pall_single PallRayDiag): a sum of 1 mushroom steps, 2 the
     * storm frame, 4 smoke steps, 8 pall steps; 0 as shipped.
     */
    public static volatile int rays;
    /** False: the pall rays ignore the depth where the dust lets DUST_SEEN_T through (fx_pall.glsl PALL_DUST_SEEN). */
    public static volatile boolean dustSeen = true;
    /** Above 0: the pall rays take this many steps instead of the rung's (a cost split of a lower floor); 0 as shipped. */
    public static volatile int raySteps;
    /** False: the display composite reads the dust at full resolution (its own wallLayer), not the layer frame's read. */
    public static volatile boolean halfWall = true;
    private DustWallDiag() {}
}
