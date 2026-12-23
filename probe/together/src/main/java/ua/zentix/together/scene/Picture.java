package ua.zentix.together.scene;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.*;
import net.minecraft.world.phys.Vec3;
import ua.zentix.matter.Matter;
import ua.zentix.matter.source.*;
import ua.zentix.together.Site;
import ua.zentix.together.api.BlockFacts;
import ua.zentix.together.fire.Blaze;

/** What each part shows of a {@link Site}: its own matter, its own lights, nothing twice. Blast: gases and soot. Destruction: dust of what broke. Fire: its smoke and light. */
public final class Picture {
    /** Mass extinction, m²/kg: soot, smoke of wood. */
    private static final double SOOT = 8700, TAR = 4500;
    private static final Dust WOOD = Dust.of("wood dust", .66, .57, .45), SMOKE = Dust.of("wood smoke", .50, .50, .50), EARTH = Dust.EARTH;
    /** What a cubic metre of broken wall gives to the air, m² of extinction (est., held to frames: the air of the yard stays seen through). */
    private static final double DUST = 14;

    private final Site site; private final Random rnd = new Random(5); private double sinceDust, sinceSmoke; private long seed = 1;
    private final Map<Long, double[]> dust = new HashMap<>(); private List<Blaze.Hearth> hearths = List.of();

    public Picture(Site site) {
        this.site = site;
        Scene.ONE.lamps(to -> { for (var h : hearths) { double k = Math.min(1.4, h.watts() / 2.5e6) * (.85 + .3 * rnd.nextDouble()); to.at(h.at().x, h.at().y + .8, h.at().z, .9 + .5 * h.radius(), 3.4 * k, 1.35 * k, .3 * k); } });
    }

    /** Blast: hot products with their soot, earth dust the push lifts, light of the ball. */
    public void burst(Vec3 at, double kg) {
        double c = Math.cbrt(kg), r = 1.5 * c;
        Emitter ball = Emitter.of(Amounts.heat(kg * 3e6).plus(Amounts.gas(kg * .7)).plus(Amounts.matter(kg * .19 * .03 * 1e4, 0, 0, 0)).plus(Amounts.outward(kg * 200 / Amounts.RHO)), 0, .02 * c, 6, new Emitter.Course() {
            @Override public double share(double f) { return Math.pow(f, 1.5); }
            @Override public Shape shape(double f) { double n = r * Math.sqrt(Math.max(f, .02)); return Shape.ball(0, Math.max(0, .5 * n - at.y + ground()), 0, n); }
        }, WOOD, .9, 11);
        Emitter ring = Emitter.of(Amounts.matter(0, 260, 60, 0).plus(Amounts.outward(900)), .02, .5, 6, new Emitter.Course() {
            @Override public double share(double f) { return f * f; }
            @Override public Shape shape(double f) { double n = 3 + 9 * f; return Shape.ring(ground() - at.y, n - 3, n, .4 + .8 * f); }
        }, EARTH, .8, 12);
        double end = .11 * c;
        Scene.ONE.add(MatterSource.of(ball, ring), at, ground(), seed++).sudden().glow(new Matter.Glow() {
            @Override public double end() { return end; }
            @Override public void at(double age, double[] o) { double f = age / end, hot = Math.pow(1 - Math.min(f, 1), 1.5); o[0] = o[2] = 0; o[1] = at.y - ground() + f; o[3] = f < 1 ? r * (.5 + .5 * f) : 0; o[4] = 60 * hot; o[5] = 30 * hot * (1 - .4 * f); o[6] = 11 * hot * (1 - .8 * f); }
        });
        Scene.ONE.shake(.5);
    }
    private double ground() { return site.wreck.low.getY(); }

    /** Every frame, {@code dt} s after the last: what the model broke since, and the smoke of a second of fire. */
    public void frame(double dt) {
        var level = Minecraft.getInstance().level; var s = site.wreck.sim; var o = site.wreck.low;
        for (float[] c : s.crumbs) {
            var b = site.wreck.states[(int) c[0]]; double x = o.getX() + c[1], y = o.getY() + c[2], z = o.getZ() + c[3]; boolean glass = BlockFacts.of(b).kind() == BlockFacts.Kind.GLASS;
            for (int i = 0; i < (glass ? 9 : 7); i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, b), true, x + g() * .3, y + g() * .3, z + g() * .3, c[4] / 20 + g() * .12, c[5] / 20 + g() * .12, c[6] / 20 + g() * .12);
            if (!glass) gives(x, y, z, DUST);
        }
        for (float[] c : s.dust) gives(o.getX() + c[0], o.getY() + c[1], o.getZ() + c[2], DUST * .45 * c[3]);
        s.crumbs.clear(); s.dust.clear();
        // one source for a place and a moment of the fall, never one a block
        if ((sinceDust += dt) >= .1 && !dust.isEmpty()) {
            for (double[] d : dust.values()) { double n = d[3]; Vec3 at = new Vec3(d[0] / n, d[1] / n, d[2] / n); Scene.ONE.add(MatterSource.of(Emitter.steady(Amounts.matter(0, .8 * n, .2 * n, 0).plus(Amounts.outward(n * .5)), 0, .15, Shape.ball(0, 0, 0, 1.6), WOOD, .7, seed)), at, ground(), seed++); }
            dust.clear(); sinceDust = 0;
        }
        hearths = site.blaze.state();
        if ((sinceSmoke += dt) >= .5) {
            sinceSmoke = 0;
            for (var h : hearths) {
                double kg = h.watts() / 15e6 * .5, flame = Math.clamp(.235 * Math.pow(h.watts() / 1e3, .4) - 2.04 * h.radius(), .8, 4);
                Amounts a = Amounts.heat(h.watts() * .7 * .5).plus(Amounts.matter(kg * .018 * SOOT, kg * .012 * TAR, 0, 0));
                Scene.ONE.add(MatterSource.of(Emitter.steady(a, 0, .5, Shape.column(0, .3, 0, 0, flame, 0, h.radius()), SMOKE, .5, seed)), h.at(), ground(), seed++);
            }
        }
        for (var h : hearths) if (rnd.nextDouble() < dt * h.watts() / 6e5) level.addParticle(rnd.nextInt(4) == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME, true, h.at().x + g() * h.radius(), h.at().y + .6 + rnd.nextDouble() * 1.5, h.at().z + g() * h.radius(), g() * .02, .05 + rnd.nextDouble() * .08, g() * .02);
    }
    private void gives(double x, double y, double z, double much) {
        double[] d = dust.computeIfAbsent(net.minecraft.core.BlockPos.asLong((int) Math.floor(x / 3), (int) Math.floor(y / 3), (int) Math.floor(z / 3)), k -> new double[4]); d[0] += x * much; d[1] += y * much; d[2] += z * much; d[3] += much;
    }
    private double g() { return rnd.nextGaussian(); }
}
