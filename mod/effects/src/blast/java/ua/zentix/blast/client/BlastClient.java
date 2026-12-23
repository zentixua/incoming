package ua.zentix.blast.client;

import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Running;
import ua.zentix.base.api.Shock;
import ua.zentix.blast.law.Water;
import ua.zentix.blast.run.Shown;
import ua.zentix.matter.Matter;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.scene.Scene;

/** Shows and sounds explosions, all of it from {@link Shown.Seen}: everyone sees the same one. */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class BlastClient {
    /** Told later than this, s, it is over for ear and eye; its smoke is not. */
    private static final double NEWS = .5;

    private record Burning(Vec3 at, double ground, long born, Fireball ball) {}

    private final List<Burning> burning = new ArrayList<>();
    private final FireDraw draw = new FireDraw();

    public BlastClient(IEventBus bus) {
        bus.addListener(draw::register);
        Running.watch(Shown.TYPE, new Running.Watcher<>() {
            @Override
            public void began(Running.Shown<Shown.Seen> e) {
                BlastClient.this.began(e);
            }

            @Override
            public void ended(Running.Shown<Shown.Seen> e) {}
        });
        // after the volume
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && !burning.isEmpty()) draw(e);
        });
    }

    /** Clouds given in this world, by the tick of the blast: who walks off and comes back is told again. */
    private final Int2LongOpenHashMap given = new Int2LongOpenHashMap();
    private WeakReference<ClientLevel> where = new WeakReference<>(null);

    private boolean again(Running.Shown<Shown.Seen> e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (where.get() != level) {
            given.clear();
            where = new WeakReference<>(level);
        }
        given.values().removeIf(born -> born < level.getGameTime() - Shown.LASTS);
        boolean again = given.containsKey(e.id()) && given.get(e.id()) == e.born();
        given.put(e.id(), e.born());
        return again;
    }

    private void began(Running.Shown<Shown.Seen> e) {
        if (again(e)) return;
        Shown.Seen s = e.state();
        Vec3 at = e.at();
        long seed = e.id() * 7919L;
        double age = Math.max(0, Minecraft.getInstance().level.getGameTime() - e.born()) / 20.;
        boolean wet = s.water() > 0;
        BlockState under = s.ground();
        Material of = BlockFacts.of(under).material();
        Vec3 from = wet ? at.add(0, -s.high(), 0) : at;
        boolean liquid = !under.getFluidState().isEmpty();
        Shot shot = Shot.bare(s.kg(), Shot.TNT);
        boolean few = burning.size() >= MANY || at.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > FAR_OFF;
        MatterSource source = wet ? WaterBlast.of(shot, -s.high(), s.water(), WaterBlast.LOWER, few, seed)
                : LandBlast.of(shot, place(s, liquid ? Soil.WATER : soil(under, of), few), seed);
        Matter.Event cloud = Scene.add(source, from, wet ? from.y : at.y - s.high(), age, seed).sudden();
        double shines = wet ? s.kg() * Water.vents(s.kg(), -s.high()) : s.kg();
        if (shines > .1) {
            Fireball ball = new Fireball(shines, wet ? 0 : s.high());
            cloud.glow(new Glow(ball));
            if (age < ball.dark) burning.add(new Burning(from, wet ? from.y : at.y - s.high(), e.born(), ball));
        }
        if (age >= NEWS) return;
        heard(s, at, seed);
        Bits.crater(s, at, seed);
    }

    /** Soil goes in fewer jets while so many others burn, and this far off, m. */
    private static final int MANY = 6;
    private static final double FAR_OFF = 400;

    private static Soil soil(BlockState under, Material of) {
        Dust dust = Scene.dust(under);
        return (of != Material.SOIL && !under.is(BlockTags.SNOW) ? Soil.ROCK : dust == Dust.SAND ? Soil.SAND : dust == Dust.SNOW ? Soil.SNOW : Soil.EARTH).of(dust);
    }

    /** Its crater by the law of charges: a radius of .325·∛W, half as deep; rock gives a fifth less. */
    private static LandBlast.Place place(Shown.Seen s, Soil soil, boolean few) {
        double hole = s.digs() ? .325 * Math.cbrt(s.kg()) * (soil.loose() ? 1 : .8) : 0;
        return new LandBlast.Place(soil, s.high(), hole, Math.PI / 2 * hole * hole * hole, Double.POSITIVE_INFINITY, few, Scene.grounds());
    }

    private record Glow(Fireball ball) implements Matter.Glow {
        @Override
        public double end() {
            return ball.dark;
        }

        @Override
        public void at(double age, double[] out) {
            out[0] = out[2] = 0;
            out[1] = ball.rise(age);
            out[3] = ball.radius(age);
            ball.light(age, out, 4);
        }
    }

    private void draw(RenderLevelStageEvent e) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            burning.clear();
            return;
        }
        double now = level.getGameTime() + e.getPartialTick().getGameTimeDeltaPartialTick(false), sky = level.getSkyDarken(1);
        burning.removeIf(b -> (now - b.born) / 20 >= b.ball.dark || now < b.born - 1);
        List<FireDraw.Ball> balls = new ArrayList<>();
        double[] light = new double[3];
        for (Burning b : burning) {
            double t = Math.max(0, (now - b.born) / 20), fire = b.ball.fire(t, sky);
            if (fire < .01) continue;
            b.ball.light(t, light, 0);
            balls.add(new FireDraw.Ball(b.at.add(0, b.ball.rise(t), 0), b.ground, b.ball.radius(t), b.ball.picture(t), fire, .5 * Math.min(1, light[0] / 6)));
        }
        draw.draw(e, balls);
    }

    // ---- ear and body ----

    private record Later(BlastSound.Coming sound, Vec3 from, long seed) {}

    private static final List<Later> LATER = new ArrayList<>();
    private static WeakReference<ClientLevel> in = new WeakReference<>(null);

    /** The world left takes its sounds along, before the first of a new one. */
    private static void of(ClientLevel level) {
        if (in.refersTo(level)) return;
        in = new WeakReference<>(level);
        LATER.clear();
    }

    private static void heard(Shown.Seen s, Vec3 at, long seed) {
        of(Minecraft.getInstance().level);
        double kg = s.kg();
        // water lets little of the wave out, dull and deep (est.)
        BlastMix.Charge c = s.water() > 0 ? new BlastMix.Charge(Math.max(100, kg), Math.max(.02 * kg, Shock.GROUND * kg * Water.vents(kg, -s.high())), .15)
                : new BlastMix.Charge(kg, Shock.GROUND * kg, 1);
        LATER.add(new Later(new BlastSound.Coming(c, at, s.high(), BlastSound.porous(s.ground()), seed), at, seed));
    }

    static {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            ClientLevel level = Minecraft.getInstance().level;
            of(level);
            if (level != null && !Minecraft.getInstance().isPaused()) LATER.removeIf(l -> l.sound.tick(level, peak -> {
                // the push and the blow on the ears come with the wave
                Scene.shake(Math.min(1, Math.sqrt(peak / 6e4)));
                Scene.ear(Math.min(1, Math.max(0, Math.log10(peak / 3e3)) / 1.5));
                Bits.front(l.from, peak, l.seed);
            }));
        });
    }
}
