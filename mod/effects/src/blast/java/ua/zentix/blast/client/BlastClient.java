package ua.zentix.blast.client;

import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Running;
import ua.zentix.base.api.SiteAir;
import ua.zentix.base.api.Trace;
import ua.zentix.blast.law.Fireball;
import ua.zentix.blast.law.Water;
import ua.zentix.blast.run.Shown;
import ua.zentix.matter.Matter;
import ua.zentix.matter.source.Cause;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.scene.Scene;

/** Shows and sounds explosions, all of it from {@link Shown.Seen}: everyone sees the same one. */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class BlastClient {
    /** Told later than this, s, its flash is over, and its sound is heard only by who is still ahead of it; its smoke hangs there. */
    private static final double NEWS = .5;

    private record Burning(Vec3 at, double ground, long born, Fireball ball, Room room) {
        /** The ball at {@code t} s as its walls leave it: x, y, z from the burst and radius, m. */
        double[] held(double t, float partial) {
            double x = ball.ballX(t), y = ball.ballHeight(t), z = ball.ballZ(t), law = ball.ballRadius(t), r = Math.min(law, room.at(partial));
            double k = room.held(r, law, Math.sqrt(x * x + y * y + z * z), partial);
            return new double[]{x * k, y * k, z * k, r};
        }

        /** Once a tick. */
        void walls(ClientLevel level) {
            double t = Math.max(0, level.getGameTime() - born) / 20., x = ball.ballX(t), y = ball.ballHeight(t), z = ball.ballZ(t);
            room.tick(level, at, ball.ballRadius(t) + Math.sqrt(x * x + y * y + z * z));
        }
    }

    /** A mod with a picture of fire of its own (its light on the land, its glare, its far sight) that shows every explosion's in it. */
    public interface Fires {
        /**
         * @param at   middle of the charge, or the place on the water it breaks out of
         * @param high over the ground, m
         * @param age  of the explosion, s
         * @return how it lights smoke; null: not shown, the library draws it
         */
        @Nullable
        Matter.Glow show(ClientLevel level, Vec3 at, double kg, double high, boolean water, double age, long seed);
    }

    private static Fires fires = (level, at, kg, high, water, age, seed) -> null;

    /** At the client's setup. */
    public static void fires(Fires one) {
        fires = one;
    }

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
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null && !Minecraft.getInstance().isPaused()) burning.forEach(b -> b.walls(level));
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && !burning.isEmpty()) draw(e);
        });
    }

    /** Clouds given in this world, by the tick of the blast: who walks off and comes back is told again. */
    private static final Int2LongOpenHashMap GIVEN = new Int2LongOpenHashMap();

    private boolean again(Running.Shown<Shown.Seen> e) {
        ClientLevel level = Minecraft.getInstance().level;
        of(level);
        GIVEN.values().removeIf(born -> born < level.getGameTime() - Shown.LASTS);
        boolean again = GIVEN.containsKey(e.id()) && GIVEN.get(e.id()) == e.born();
        GIVEN.put(e.id(), e.born());
        return again;
    }

    private void began(Running.Shown<Shown.Seen> e) {
        if (again(e)) return;
        Shown.Seen s = e.state();
        Vec3 at = e.at();
        long seed = e.id() * 7919L;
        double age = Math.max(0, Minecraft.getInstance().level.getGameTime() - e.born()) / 20.;
        if (Trace.on()) Trace.write("blast.shown", at, s.kg(), at.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()), "kg, m from the eye: %.1f s old", age);
        boolean wet = s.water() > 0;
        BlockState under = s.ground();
        Material of = BlockFacts.of(under).material();
        Vec3 from = wet ? at.add(0, -s.high(), 0) : at;
        boolean liquid = !under.getFluidState().isEmpty();
        Shot shot = Shot.bare(s.kg(), Shot.TNT);
        boolean few = burning.size() >= MANY || at.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > FAR_OFF;
        MatterSource source = wet ? WaterBlast.of(shot, -s.high(), s.water(), WaterBlast.LOWER, few, seed)
                : LandBlast.of(shot, place(s, liquid ? Soil.WATER : soil(under, of), few), seed);
        if (Scene.soaked(Minecraft.getInstance().level, at)) source = source.soaked();
        Matter.Event cloud = Scene.add(wet ? Cause.WATER : Cause.CHARGE, source, from, wet ? from.y : at.y - s.high(), age, seed).sudden();
        double shines = wet ? s.kg() * Water.vents(s.kg(), -s.high()) : s.kg();
        if (shines > .1) {
            ClientLevel level = Minecraft.getInstance().level;
            double high = wet ? 0 : s.high();
            Matter.Glow glow = fires.show(level, from, shines, high, wet || under.getFluidState().is(FluidTags.WATER), age, seed);
            if (glow == null) {
                Air air = Air.of(level);
                Fireball ball = new Fireball(shines, 0, 0, high, SiteAir.of(air, air.humidity()));
                Burning one = new Burning(from, wet ? from.y : at.y - s.high(), e.born(), ball, new Room(ball.widest()));
                one.walls(level);
                glow = new Glow(one);
                if (age < ball.fireSeconds) burning.add(one);
            }
            cloud.glow(glow);
        }
        heard(s, at, age, seed);
        if (age < NEWS) Bits.crater(s, at, seed);
    }

    /** Soil goes in fewer jets while so many others burn, and this far off, m. */
    private static final int MANY = 6;
    private static final double FAR_OFF = 400;

    private static Soil soil(BlockState under, Material of) {
        Dust dust = Scene.dust(under);
        return (of != Material.SOIL && !under.is(BlockTags.SNOW) ? Soil.ROCK : dust == Dust.SAND ? Soil.SAND : dust == Dust.SNOW ? Soil.SNOW : Soil.EARTH).of(dust);
    }

    /**
     * Its crater by the law of charges: a radius of .325·∛W, .7 of it in what is hard, a bowl half as deep; of a charge over the ground as much
     * less as it digs less. The hole in the world is wider than the law's ({@link ua.zentix.blast.law.Blast#CRATER}), its dust is the law's.
     */
    static LandBlast.Place place(Shown.Seen s, Soil soil, boolean few) {
        double hole = .325 * Math.cbrt(s.kg() * s.digs()) * (soil.loose() ? 1 : .7);
        return new LandBlast.Place(soil, s.high(), hole, Math.PI / 2 * hole * hole * (hole / 2), Double.POSITIVE_INFINITY, few, Scene.grounds());
    }

    private record Glow(Burning of) implements Matter.Glow {
        private static final double[] LIGHT = new double[4];

        @Override
        public double end() {
            return of.ball.fireSeconds;
        }

        @Override
        public void at(double age, double[] out) {
            System.arraycopy(of.held(age, 1), 0, out, 0, 4);
            of.ball.emittedLight(age, LIGHT);
            System.arraycopy(LIGHT, 0, out, 4, 3);
        }
    }

    private void draw(RenderLevelStageEvent e) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            burning.clear();
            return;
        }
        // a long and a float make a float, which in a world of some days holds no part of a tick
        double now = level.getGameTime() + (double) e.getPartialTick().getGameTimeDeltaPartialTick(false), sky = level.getSkyDarken(1);
        burning.removeIf(b -> (now - b.born) / 20 >= b.ball.fireSeconds || now < b.born - 1);
        List<FireDraw.Ball> balls = new ArrayList<>();
        double[] light = new double[4];
        for (Burning b : burning) {
            double t = Math.max(0, (now - b.born) / 20), fire = Fireball.glowShare(b.ball.ballKelvin(t), sky);
            if (fire < .01) continue;
            b.ball.emittedLight(t, light);
            double[] held = b.held(t, e.getPartialTick().getGameTimeDeltaPartialTick(false));
            balls.add(new FireDraw.Ball(b.at.add(held[0], held[1], held[2]), b.ground, held[3], b.ball.picture(t), fire, .5 * Math.min(1, light[0] / 6)));
        }
        draw.draw(e, balls);
    }

    // ---- ear and body ----

    private record Later(BlastSound.Coming sound, Vec3 from, long seed) {}

    private static final List<Later> LATER = new ArrayList<>();
    private static WeakReference<ClientLevel> in = new WeakReference<>(null);

    /** Nothing more is on its way to the ear. */
    static void hush() {
        LATER.clear();
    }

    /** The world left takes its sounds and clouds along, before the first of a new one. */
    private static void of(ClientLevel level) {
        if (in.refersTo(level)) return;
        in = new WeakReference<>(level);
        LATER.clear();
        GIVEN.clear();
    }

    private static void heard(Shown.Seen s, Vec3 at, double age, long seed) {
        of(Minecraft.getInstance().level);
        double away = at.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        List<Shown.Beat> beats = s.beats().isEmpty() ? List.of(new Shown.Beat(0, s.kg())) : s.beats();
        for (int i = 0; i < beats.size(); i++) {
            Shown.Beat b = beats.get(i);
            // water lets little of the wave out, dull and deep (est.)
            double works = s.works(b.kg()), ago = age < NEWS ? b.ago() : b.ago() + 20 * age;
            // told later than it went by: that ear was not there
            if (age >= NEWS && 20 * BlastSound.arrival(works, away) <= ago) continue;
            BlastMix.Charge c = s.water() > 0 ? new BlastMix.Charge(Math.max(100, b.kg()), works, .15) : new BlastMix.Charge(b.kg(), works, 1);
            LATER.add(new Later(new BlastSound.Coming(c, s.out(), at, s.high(), BlastSound.porous(s.ground()), ago, seed + 104_729L * i), at, seed + i));
        }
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
