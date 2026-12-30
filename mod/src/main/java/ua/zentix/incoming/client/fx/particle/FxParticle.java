package ua.zentix.incoming.client.fx.particle;

import ua.zentix.blast.law.Thermal;
import ua.zentix.incoming.client.fx.ClientAir;
import ua.zentix.base.api.Air;
import ua.zentix.incoming.util.OpenBox;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import ua.zentix.incoming.client.far.FarSprites;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxFrame;
import ua.zentix.incoming.client.fx.layer.FxQuads;

import java.util.List;

/**
 * Effects particle configured by {@link Fx.Spec}: growth slows, air drag brakes it, hot matter rises or settles,
 * wind carries it, it rotates; colour and opacity change over life, incandescence (internal fire glow) fades.
 * Incandescent smoke is emissive and orange-lit — the fireball thus “cools” into black smoke. A spark is a luminous
 * streak along velocity, optionally leaving a smoky tail; the shock ring lies on the ground.
 * <p>
 * Object lives in a pool ({@link FxPool}) and is reused: {@link #init} copies configuration (snapshot — template may be
 * changed and spawned again); flight state has its own fields. Moves and collides like a vanilla particle
 * ({@code Particle.move}: 0.2-block bounds, stops on vertical collision).
 */
public final class FxParticle {
    private static final double MAX_COLLISION_SPEED_SQR = 100 * 100;
    private static final double HALF = 0.1, HEIGHT = 0.2;

    // ---------------------------------------------------------------- configuration (Spec snapshot)
    Fx.Kind kind;
    FxBudget budget;
    private float size0, size1;
    private boolean growFast;
    private int life;
    private float r0, g0, b0, r1, g1, b1, colorCurve, alpha;
    private int fadeIn, fadeAfter;
    private float fadeFrom, glow, glowTicks, drag, rise, gravity, wind, driftX, driftZ;
    private Fx.@org.jetbrains.annotations.Nullable Thermal thermal;
    private boolean paper, prelit;
    /** Emissive overexposure ({@link Fx.Spec#hdr}). */
    private float hdr;
    private boolean collide, spent, smooth;
    /** Billow chain ({@link Fx.Spec#chain}): path direction and billow spacing; step 0 — no chain. */
    private float chainX, chainY, chainZ, chainGap;
    private float streak;
    /** Smoke the particle sheds ({@link Fx.Spec#smoke}): its source and trail in it, soot, kg/s, heat, W, until share of life. */
    private double smokeSoot, smokeHeat;
    private float smokeUntil;
    @org.jetbrains.annotations.Nullable
    private ua.zentix.incoming.client.fx.smoke.Puffs smoke;
    private int smokeChain;
    /** Trail numbers within a shared source ({@link Fx.Spec#smoke}). */
    private static int chains;

    // ---------------------------------------------------------------- state
    double x, y, z, xo, yo, zo;
    private double xd, yd, zd;
    private int age;
    private float roll, oRoll, spin;
    /** Billow index in set (smoke — 4 billows × 4 dispersal stages). */
    private int variant;
    private boolean onGround, stopped;
    /** World light at the particle (packed, like {@link LevelRenderer#getLightColor}) — once per tick. */
    private int worldLight;
    /** Block the light was read in ({@link BlockPos#asLong}). */
    private long lightCell;
    /** Light reread period within one block, ticks. */
    private static final int LIGHT_TICKS = 4;
    boolean dead;

    // ---------------------------------------------------------------- frame appearance
    private float quadSize, rCol, gCol, bCol, aCol;

    void init(Fx.Spec s, double px, double py, double pz, float sizeScale0, float sizeScale1, RandomSource random, ClientLevel level) {
        kind = s.kind;
        budget = s.budget;
        size0 = s.size0 * sizeScale0;
        size1 = s.size1 * sizeScale1;
        growFast = s.growFast;
        life = Math.max(1, s.life);
        r0 = s.r0;
        g0 = s.g0;
        b0 = s.b0;
        r1 = s.r1;
        g1 = s.g1;
        b1 = s.b1;
        colorCurve = s.colorCurve;
        alpha = s.alpha;
        fadeIn = s.fadeIn;
        fadeAfter = s.fadeAfter;
        fadeFrom = s.fadeFrom;
        glow = s.glow;
        glowTicks = s.glowTicks;
        drag = s.drag;
        rise = s.rise;
        gravity = s.gravity;
        wind = s.wind;
        driftX = s.driftX;
        driftZ = s.driftZ;
        thermal = s.thermal;
        paper = s.paper;
        prelit = s.prelit;
        hdr = s.hdr;
        collide = s.collide;
        spent = s.spent;
        smooth = s.smooth;
        chainX = s.chainX;
        chainY = s.chainY;
        chainZ = s.chainZ;
        chainGap = s.chainGap;
        streak = s.streak;
        smokeSoot = s.smokeSoot;
        smokeHeat = s.smokeHeat;
        smokeUntil = s.smokeUntil;
        smoke = s.smokeTrail;
        smokeChain = chains++;
        x = xo = px;
        y = yo = py;
        z = zo = pz;
        xd = s.vx;
        yd = s.vy;
        zd = s.vz;
        age = s.age;
        // flames start at a random frame of their loop; the fireball's variety is its mirror image
        // a flame starts where its whole life fits before the loop's end: the baked frames are consecutive simulation frames, and
        // the loop's last frame does not lead into its first (a cut, not a step)
        variant = random.nextInt(kind == Fx.Kind.FIRE ? flameStarts(life) : 8);
        // baked fire frames keep their top up (flames rise, the fireball's soot climbs): no roll
        boolean upright = kind == Fx.Kind.FIRE || kind == Fx.Kind.FIREBALL || kind == Fx.Kind.VEIL;
        roll = oRoll = upright ? 0 : random.nextFloat() * Mth.TWO_PI;
        spin = upright ? 0 : s.spin * (random.nextFloat() - 0.5f) * 2;
        onGround = stopped = dead = false;
        worldLight = light(level);
        quadSize = size0;
    }

    /** How far this tick has got: {@link #WAITS} nothing of it yet, {@link #MEETS} all but its way past blocks and what comes after that, {@link #DONE}. */
    private byte got;
    private static final byte WAITS = 0, MEETS = 1, DONE = 2;

    /**
     * The part of a tick that only reads the world and changes nothing but this particle, on any thread while the game's own stands ({@link Shares}): all of it for a piece in open air. What draws a smoke
     * trail or is about to meet a block waits for {@link #tick}: vanilla's sweep has other mods' code in it.
     */
    void ahead(ClientLevel level, Air air) {
        got = WAITS;
        if (smoke != null) return;
        lead(air);
        if (dead) got = DONE;
        else if (!open(level)) got = MEETS;
        else {
            if (!stopped) onGround = false;
            go(xd, yd, zd);
            after(level);
            got = DONE;
        }
    }

    /** Tick: age, rise, wind, movement with collisions; spark tail. What {@link #ahead} has done of it is not done again. */
    void tick(ClientLevel level, Air air) {
        if (got == WAITS) lead(air);
        if (got != DONE && !dead) {
            move(level, xd, yd, zd);
            after(level);
        }
        got = WAITS;
    }

    private void lead(Air air) {
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        if (age++ >= life) {
            dead = true;
            return;
        }
        // hot matter rises quickly, cooled matter barely rises
        if (thermal != null) yd = thermal.lift(age) - thermal.lift(age - 1);
        else yd += rise * (0.15 + 0.85 * Math.exp(-age / 40.0)) - gravity;
        // world wind: air pulls the particle toward its velocity (steady state — wind speed × windage)
        double push = wind == 0 ? 0 : air.speed(y) / 20 * wind * (1 - drag) / drag;
        xd += air.wind().x() * push + driftX;
        zd += air.wind().z() * push + driftZ;
        if (kind == Fx.Kind.FLAKE && !onGround) {
            // flakes swirl while falling
            xd += 0.003 * Mth.sin(age * 0.21f + variant);
            zd += 0.003 * Mth.cos(age * 0.17f + variant * 1.3f);
        }
    }

    private void after(ClientLevel level) {
        if (spent && onGround) {
            // the smoke it drew ends where it lies
            if (smoke != null && smokeSoot > 0 && (float) age / life <= smokeUntil) smoke();
            dead = true;
            return;
        }
        xd *= drag;
        yd *= drag;
        zd *= drag;
        roll += spin;
        // flakes tumble until settled
        if (kind != Fx.Kind.FLAKE) spin *= 0.985f;
        else if (onGround) spin = 0;
        if (onGround && collide) {
            xd *= 0.7;
            zd *= 0.7;
        }
        // block and sky light levels change with blocks and moving lights, not with the particle's age: read again on
        // entering another block, otherwise every LIGHT_TICKS (LambDynamicLights makes each read a locked lookup over its
        // light sources, a few percent of the frame for a nuclear wave's flakes and debris)
        long cell = BlockPos.asLong(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        // in the open the next block is as light: what flies there changes block every tick, and asks only as often as what lies
        if (cell != lightCell && worldLight != LightTexture.FULL_SKY || (age + variant) % LIGHT_TICKS == 0) worldLight = light(level);
        if (smoke != null && smokeSoot > 0 && age % SMOKE_EVERY == 0 && (float) age / life <= smokeUntil) smoke();
    }

    /**
     * A puff of the particle's smoke trail every {@link #SMOKE_EVERY} ticks, holding what it shed since the last
     * ({@link Fx.Spec#smoke}); its source ends by itself a second after its last puff ({@code Puffs}).
     */
    private void smoke() {
        double now = ua.zentix.incoming.client.fx.smoke.SmokeClock.seconds(0), dt = SMOKE_EVERY / 20.0;
        // what was shed lies along the way flown; a billow of it holds the heat of a piece as long as it is wide, not of all of the way
        double way = Math.sqrt(xd * xd + yd * yd + zd * zd) * SMOKE_EVERY;
        smoke.add(smokeChain, x, y, z, now, smokeHeat * dt * threadShare(way), SMOKE_KELVIN, SMOKE_R, smokeSoot * dt, 0, 0, Double.NaN);
    }

    /**
     * Ticks between a burning particle's smoke puffs: a trail needs no denser nodes (a drop at 20–40 m/s lays a piece of 4–8 m,
     * its noise gives the detail), and every node is a trail piece the frame holds and plans.
     */
    static final int SMOKE_EVERY = 4;

    /** Share of the heat shed over {@code way} m that one billow of the thread holds. */
    static double threadShare(double way) {
        return Math.min(1, 2 * SMOKE_R / Math.max(way, 1e-3));
    }

    /** Radius of that gas at least, m (est.: the wake of a drop the size of a fist). */
    private static final double SMOKE_R = 0.12;

    /** Gas of a burning drop's flame as it leaves it, K (est.: a small flame's tip, as {@code FirePlume.excess} near its top). */
    private static final double SMOKE_KELVIN = 600;

    /** Like {@code Particle.move}: 0.2-block bounds, block collisions; landing stops all further motion. */
    private void move(ClientLevel level, double dx, double dy, double dz) {
        if (stopped) return;
        double ix = dx, iy = dy, iz = dz;
        // known already of what went ahead
        if (got == MEETS || !open(level)) {
            Vec3 v = Entity.collideBoundingBox(null, new Vec3(dx, dy, dz), new AABB(x - HALF, y, z - HALF, x + HALF, y + HEIGHT, z + HALF), level,
                    List.of());
            dx = v.x;
            dy = v.y;
            dz = v.z;
        }
        go(dx, dy, dz);
        // a ceiling stops only the rise: what hits it falls back
        if (iy > 0 && dy < iy) yd = 0;
        else if (iy <= -1.0E-5F && Math.abs(dy) < 1.0E-5F) stopped = true;
        onGround = iy != dy && iy < 0;
        if (ix != dx) xd = 0;
        if (iz != dz) zd = 0;
    }

    /** Nothing is in the way of this tick's motion: in open air the sweep returns it unchanged, so it is skipped (thousands of flakes and debris a tick). */
    private boolean open(ClientLevel level) {
        return stopped || !collide || xd == 0 && yd == 0 && zd == 0 || xd * xd + yd * yd + zd * zd >= MAX_COLLISION_SPEED_SQR
                || OpenBox.clear(level, x - HALF, y, z - HALF, x + HALF, y + HEIGHT, z + HALF, xd, yd, zd);
    }

    private void go(double dx, double dy, double dz) {
        if (stopped) return;
        x += dx;
        y += dy;
        z += dz;
    }

    private int light(ClientLevel level) {
        int bx = Mth.floor(x), by = Mth.floor(y), bz = Mth.floor(z);
        lightCell = BlockPos.asLong(bx, by, bz);
        if (!kind.lit) return LightTexture.FULL_BRIGHT;
        // no client chunk (beyond render distance: salvo smoke the viewer moved away from) — open sky, like the trail
        // trail ({@code FarFlightView}); vanilla particles are dark there, making billows black beads on a light trail
        return level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(bx), SectionPos.blockToSectionCoord(bz))
                ? LevelRenderer.getLightColor(level, new BlockPos(bx, by, bz)) : LightTexture.FULL_SKY;
    }

    /** Incandescence 0..1: exponential decay over {@code glowTicks}. */
    private float heat(float partial) {
        if (glow <= 0) return 0;
        return glow * (float) Math.exp(-(age + partial) / Math.max(1f, glowTicks));
    }

    /** Size, colour and opacity at {@code age + partial}. */
    private void update(float partial) {
        float f = Mth.clamp((age + partial) / life, 0, 1);
        float grow = 1 - (1 - f) * (1 - f) * (1 - f) * (growFast ? (1 - f) : 1);
        quadSize = size0 + (size1 - size0) * grow;
        float cf = (float) Math.pow(f, colorCurve);
        float r = Mth.lerp(cf, r0, r1), g = Mth.lerp(cf, g0, g1), b = Mth.lerp(cf, b0, b1);
        float heat = heat(partial);
        if (heat > 0 && kind.lit) {
            // internal fire lighting
            r = Math.min(1, r + heat * 1.0f);
            g = Math.min(1, g + heat * 0.45f);
            b = Math.min(1, b + heat * 0.12f);
        }
        if (prelit) {
            float k = openSky();
            r *= k;
            g *= k;
            b *= k;
        }
        rCol = r;
        gCol = g;
        bCol = b;
        float since = age + partial - fadeAfter;
        float in = since < 0 ? 0 : fadeIn <= 0 ? 1 : Mth.clamp(since / fadeIn, 0, 1);
        float out = f < fadeFrom ? 1 : 1 - (f - fadeFrom) / (1 - fadeFrom);
        aCol = alpha * in * Math.max(0, out);
    }

    /**
     * Local particle light relative to open sky 0..1 ({@link Fx.Spec#prelit}: colour already sky-lit): under a roof —
     * by skylight and block light, using vanilla brightness curve (level f → f / (4 − 3f)).
     */
    private float openSky() {
        float f = Math.max(LightTexture.sky(worldLight), LightTexture.block(worldLight)) / 15f;
        return f / (4 - 3 * f);
    }

    /** Lightmap input: world light, incandescent smoke no darker than fire glow; prelit matter bypasses it. */
    private int lightColor(float partial) {
        if (!kind.lit || prelit) return LightTexture.FULL_BRIGHT;
        int block = Math.max(LightTexture.block(worldLight), (int) (heat(partial) * 15));
        return LightTexture.pack(block, LightTexture.sky(worldLight));
    }

    /** Maximum particle radius (frame culling): entire quad, including a spark's streak. */
    double reach() {
        double v = Math.sqrt(xd * xd + yd * yd + zd * zd);
        return Math.max(size0, size1) + v * (1 + streak);
    }

    /** Dense billow region — about 0.7 of its quad (soft smoke texture). */
    static final float DENSE = 0.7f;

    /**
     * Opacity share of a chain billow ({@link Fx.Spec#chain}). Screen neighbour spacing — {@code gap · sin θ}
     * (θ — path/view-ray angle; eye distance cancels), dense billow width — {@code width}.
     * Gap between billows (width at most spacing) — no billow: a chain of dots; at two-step width, where every point
     * is covered by two billows, fully visible.
     */
    static float chainShare(float width, float gap, float sin) {
        float step = gap * sin;
        if (step <= 1e-6f) return 1;
        float t = Mth.clamp(width / step - 1, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Add custom quad to the frame (camera-relative coordinates); skip transparent quads. */
    void emit(FxFrame frame, FxQuads out, float partial) {
        update(partial);
        if (aCol <= 0.004f) return;
        double px = Mth.lerp(partial, xo, x) - frame.cam.x, py = Mth.lerp(partial, yo, y) - frame.cam.y, pz = Mth.lerp(partial, zo, z) - frame.cam.z;
        double d = Math.sqrt(px * px + py * py + pz * pz);
        // same air haze as distant visuals; toward the render boundary distant visuals replace the particle
        float a = aCol * frame.haze(d, py) * frame.near(d);
        if (a <= 0.004f) return;
        if (chainGap > 0) {
            double cos = d < 1e-6 ? 1 : (px * chainX + py * chainY + pz * chainZ) / d;
            a *= chainShare(2 * DENSE * quadSize, chainGap, (float) Math.sqrt(Math.max(0, 1 - cos * cos)));
            if (a <= 0.004f) return;
        }
        int light = lightColor(partial);
        float fog = frame.fog(px, py, pz);
        // light already opacity-premultiplied; sparks and flashes only emit (additive light)
        float r = rCol * a, g = gCol * a, b = bCol * a, cover = kind.additive ? 0 : a;
        FxAtlas.Sprite sprite = sprite(partial);
        // layer part (GPU timing by part): smoky debris tails, fire and ball, other particles
        FxQuads.Part was = out.part(budget == FxBudget.DEBRIS ? FxQuads.Part.DEBRIS
                : kind == Fx.Kind.FIRE || kind == Fx.Kind.FIREBALL ? FxQuads.Part.FIRE : FxQuads.Part.PARTICLES);
        texels(out, kind, smooth);
        out.opacity(a);
        // baked fire frames: the shader blends this frame into the next along their motion vectors
        if (kind == Fx.Kind.FIRE) out.flameMix(FxAtlas.flameMix(flameFrame(partial)));
        else if (kind == Fx.Kind.FIREBALL) out.fireballMix(FxAtlas.fireballMix(ballFrame(partial)));
        // emissive matter blooms (FxBloom): fire, sparks, flash, ball; smoke, dust, ring and ash do not
        out.emission(kind.lit ? 0 : hdr);
        switch (kind) {
            case SPARK, DROP -> streak(out, sprite, (float) px, (float) py, (float) pz, (float) d, r, g, b, cover, light, fog);
            case FLAKE -> {
                // tumbling: one quad axis alternates between full width and edge-on
                float turn = Mth.lerp(partial, oRoll, roll);
                float edge = Math.max(0.12f, Math.abs(Mth.cos(turn * 2.3f + variant)));
                out.billboard((float) px, (float) py, (float) pz, (float) d, quadSize, quadSize * edge * (paper ? 0.7f : 1), turn, sprite, r, g, b, cover,
                        0, 1, light, fog);
            }
            // drawn out along its fall
            case VEIL -> out.billboard((float) px, (float) py, (float) pz, (float) d, quadSize * 0.7f, quadSize * 1.3f, 0, sprite, r, g, b, cover,
                    quadSize * FxQuads.SOFT, 1, light, fog);
            case RING -> ring(out, sprite, (float) px, (float) py, (float) pz, (float) d, r, g, b, cover, light, fog);
            default -> {
                // fireball is a volume: quad at the front half, as at distance (FarSprites.BALL_FRONT)
                float k = kind == Fx.Kind.FIREBALL ? (float) FarSprites.front(d, FarSprites.BALL_FRONT * quadSize / FarSprites.FIREBALL) : 1;
                out.billboard((float) px * k, (float) py * k, (float) pz * k, (float) d, quadSize * k, Mth.lerp(partial, oRoll, roll), sprite, r, g, b, cover,
                        quadSize * FxQuads.SOFT, 1, light, fog);
            }
        }
        if (kind == Fx.Kind.FIRE) out.flameMix(-1);
        else if (kind == Fx.Kind.FIREBALL) out.fireballMix(-1);
        out.emission(0);
        out.part(was);
    }

    /** Start frames from which a flame living {@code life} ticks never reaches the loop's end (at least one). */
    static int flameStarts(int life) {
        return Math.max(1, FxAtlas.FLAME_FRAMES - 1 - (int) Math.ceil(life * FxAtlas.flameFps() / 20.0));
    }

    /** Flame loop position: from its random start frame at the simulation's own rate ({@code flame.json} fps, 20 ticks a second). */
    private double flameFrame(float partial) {
        return variant + (age + partial) * FxAtlas.flameFps() / 20.0;
    }

    /** Fireball burning frame over the particle's life: a short burst plays the baked burn from flash to its end. */
    private double ballFrame(float partial) {
        return Mth.clamp((age + partial) / life, 0, 1) * (FxAtlas.FIREBALL_BURN - 1);
    }

    /**
     * Texture mode of a particle's quads: smoke, the ground's dust ring, flames and the fireball are smooth when magnified (a
     * texel square beside the eye is none of them: a street camera inside a raid drew the 36 m dust ring and the fireballs as
     * texel squares 10–30 pixels wide), solid pieces (sparks, flakes, scraps) stay crisp, {@code smooth} particles are smooth
     * at any size.
     */
    public static void texels(FxQuads out, Fx.Kind kind, boolean smooth) {
        if (!smooth && soft(kind)) out.softTexels();
        else out.nearestTexels(!smooth);
    }

    /** Kinds that are matter or light, not a solid piece: sampled smoothly when a texel is larger than a pixel. */
    public static boolean soft(Fx.Kind kind) {
        return kind == Fx.Kind.RING || kind == Fx.Kind.FIRE || kind == Fx.Kind.FIREBALL;
    }

    private FxAtlas.Sprite sprite(float partial) {
        return switch (kind) {
            case FIRE -> FxAtlas.flame(flameFrame(partial));
            case SPARK, DROP -> FxAtlas.spark();
            case FLASH -> FxAtlas.flash();
            case VEIL -> FxAtlas.veil();
            case RING -> FxAtlas.ring();
            case FIREBALL -> FxAtlas.fireballAt(ballFrame(partial), (variant & 1) == 1);
            case FLAKE -> paper ? FxAtlas.paper() : FxAtlas.flake();
        };
    }

    /** Spark: backward streak over {@code streak} ticks' path, fading tail; short streak — normal quad. */
    /** Spark or drop streak; {@code cover} — opacity of the head (0: a spark only glows; a drop covers). */
    private void streak(FxQuads out, FxAtlas.Sprite sprite, float px, float py, float pz, float d, float r, float g, float b, float cover,
                        int light, float fog) {
        Vector3f dir = new Vector3f((float) xd, (float) yd, (float) zd).mul(-streak);
        float len = dir.length(), w = quadSize;
        if (len < w * 1.5f) {
            out.billboard(px, py, pz, d, w, 0, sprite, r, g, b, cover, w, 1, light, fog);
            return;
        }
        Vector3f side = new Vector3f(dir).cross(-px, -py, -pz);
        if (side.lengthSquared() < 1e-8f) return;
        side.normalize().mul(w);
        float tx = px + dir.x, ty = py + dir.y, tz = pz + dir.z;
        float u0 = sprite.u0(), u1 = sprite.u1(), v0 = sprite.v0(), v1 = sprite.v1(), um = (u0 + u1) / 2;
        out.quad(d);
        out.vertex(px - side.x, py - side.y, pz - side.z, u0, v1, r, g, b, cover, w, 1, light, fog);
        out.vertex(px + side.x, py + side.y, pz + side.z, u0, v0, r, g, b, cover, w, 1, light, fog);
        // tail thinner than the head and fading: a spark's luminous trail, a drop's motion blur
        out.opacity(0);
        out.vertex(tx + side.x * 0.3f, ty + side.y * 0.3f, tz + side.z * 0.3f, um, v0, 0, 0, 0, 0, w, 1, light, fog);
        out.vertex(tx - side.x * 0.3f, ty - side.y * 0.3f, tz - side.z * 0.3f, um, v1, 0, 0, 0, 0, w, 1, light, fog);
    }

    /** Shock ring: flat, on the ground (visible from above and below — no face culling). */
    private void ring(FxQuads out, FxAtlas.Sprite sprite, float px, float py, float pz, float d, float r, float g, float b, float cover,
                      int light, float fog) {
        // soft edge thinner than height above ground (0.25–0.4): viewed from above, ring/ground ray separation is fractions of a block
        float s = quadSize, soft = 0.125f;
        float u0 = sprite.u0(), u1 = sprite.u1(), v0 = sprite.v0(), v1 = sprite.v1();
        out.quad(d);
        out.vertex(px - s, py, pz - s, u0, v0, r, g, b, cover, soft, 1, light, fog);
        out.vertex(px - s, py, pz + s, u0, v1, r, g, b, cover, soft, 1, light, fog);
        out.vertex(px + s, py, pz + s, u1, v1, r, g, b, cover, soft, 1, light, fog);
        out.vertex(px + s, py, pz - s, u1, v0, r, g, b, cover, soft, 1, light, fog);
    }
}
