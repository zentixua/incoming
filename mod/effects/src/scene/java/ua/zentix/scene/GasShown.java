package ua.zentix.scene;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Running;
import ua.zentix.base.api.Vent;
import ua.zentix.base.api.Vents;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Cause;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.scene.sound.Roar;

/**
 * Gas out of openings as a player sees and hears it ({@link Vents}): each throws its jet of smoke and dust, as much, as hot and as fast as it is told, and roars while it blows ({@link Roar}).
 * What goes in draws the smoke before the opening back and gives none. Client thread.
 */
final class GasShown {
    /** Ticks given to the volume at once: while a stream is young, and later. */
    private static final int QUICK = 2, EVEN = 10, YOUNG = 30;
    /** Openings that give smoke at once, the strongest; what the others give comes out of the nearest of them. */
    private static final int MOST = 24;
    /** Of a kilogram: a charge's soot, and dust of a real mixture, as the charge itself gives them, m². */
    private static final double SOOT = 1e4, FINE = 107;
    /** What an opening said is kept so long after it has reached the ear, ticks. */
    private static final int KEPT = 20;

    static final class Opening {
        final ArrayDeque<Vents.Said> said = new ArrayDeque<>();
        long born, given;

        Vents.Said last() {
            return said.getLast();
        }

        /** Nothing goes through it any more; what it has sounded is still on its way to the ear. */
        void close(long now) {
            Vents.Said s = last();
            if (s.vent().kg() != 0) said.add(new Vents.Said(s.key(), s.vent().times(0), s.fades(), now));
        }
    }

    private static final class Gas {
        final int id;
        final Vec3 at;
        final Int2ObjectLinkedOpenHashMap<Opening> open = new Int2ObjectLinkedOpenHashMap<>();
        boolean over;

        Gas(int id, Vec3 at) {
            this.id = id;
            this.at = at;
        }
    }

    record Jet(Vent v, double seconds, boolean young, long seed) {}

    private final Int2ObjectLinkedOpenHashMap<Gas> all = new Int2ObjectLinkedOpenHashMap<>();
    private final Roar roar = new Roar();
    private WeakReference<ClientLevel> in = new WeakReference<>(null);

    GasShown() {
        Running.watch(Vents.TYPE, new Running.Watcher<>() {
            @Override
            public void began(Running.Shown<List<Vents.Said>> e) {
                Gas g = new Gas(e.id(), e.at());
                all.put(e.id(), g);
                for (Vents.Said s : e.state()) said(g, s, now());
            }

            @Override
            public void ended(Running.Shown<List<Vents.Said>> e) {
                Gas g = all.get(e.id());
                if (g == null) return;
                g.over = true;
                // out of reach, or a recording has jumped: then nobody has said that it blows no more
                g.open.values().forEach(o -> o.close(now()));
            }
        });
        Running.hear(Vents.NEWS, this::heard);
    }

    private static long now() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }

    private Consumer<Level> heard(long of, byte[] what) {
        return level -> Running.hear(news -> {
            Gas g = all.get((int) of);
            if (g == null) return;
            Vents.Said s = Vents.read(what, k -> g.open.containsKey(k) ? g.open.get(k).last() : null, level.getGameTime());
            if (s != null) said(g, s, level.getGameTime());
        });
    }

    private static void said(Gas g, Vents.Said s, long now) {
        Opening o = g.open.get(s.key());
        if (o == null) {
            g.open.put(s.key(), o = new Opening());
            o.born = o.given = now;
        }
        o.said.add(s);
    }

    /** The world was left. */
    private void clear() {
        all.clear();
        roar.clear();
    }

    void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (!in.refersTo(level)) {
            clear();
            in = new WeakReference<>(level);
        }
        if (level == null) return;
        if (Minecraft.getInstance().isPaused()) return;
        long now = level.getGameTime();
        List<Roar.Source> sounds = new ArrayList<>();
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (Iterator<Gas> i = all.values().iterator(); i.hasNext(); ) {
            Gas g = i.next();
            List<Jet> jets = new ArrayList<>();
            for (Iterator<Opening> k = g.open.values().iterator(); k.hasNext(); ) {
                Opening o = k.next();
                double way = ear.distanceTo(o.last().vent().at()) / Roar.SPEED * 20, old = now - way - KEPT;
                while (o.said.size() > 1 && second(o).said() < old) o.said.removeFirst();
                if (o.last().vent().kg() == 0 && o.last().said() < old) {
                    k.remove();
                    continue;
                }
                long age = now - o.born;
                int every = age < YOUNG ? QUICK : EVEN;
                if (age == 1 || now - o.given >= every) {
                    Vent v = o.last().at((o.given + now) / 2.);
                    if (v.kg() != 0) jets.add(new Jet(v, Math.max(1, now - o.given) / 20., age < YOUNG, g.id * 31L + o.last().key() * 7919L + now));
                    o.given = now;
                }
                Vent then = at(o, now - way);
                if (then != null) sounds.add(new Roar.Source(then.at(), then));
            }
            smoke(g, jets);
            if (g.over && g.open.isEmpty()) i.remove();
        }
        roar.tick(level, ear, sounds);
    }

    private static Vents.Said second(Opening o) {
        Iterator<Vents.Said> i = o.said.iterator();
        i.next();
        return i.next();
    }

    /** What went through it then; null: nothing yet. */
    static @org.jetbrains.annotations.Nullable Vent at(Opening o, double then) {
        Vents.Said found = null;
        for (Vents.Said s : o.said) if (s.said() <= then) found = s;
        return found == null || found.vent().kg() == 0 ? null : found.at(then);
    }

    private static void smoke(Gas g, List<Jet> jets) {
        if (jets.isEmpty() || System.getenv("DBG_STAYS") == null) return;//DBG
        jets.sort(Comparator.comparingDouble(j -> -Math.abs(j.v.kg()) * j.seconds));
        int n = Math.min(MOST, jets.size());
        double[] more = new double[n];
        for (int i = n; i < jets.size(); i++) {
            // what is drawn in elsewhere takes nothing from what goes out here
            if (jets.get(i).v.kg() < 0) continue;
            int near = 0;
            for (int k = 1; k < n; k++) if (jets.get(k).v.at().distanceToSqr(jets.get(i).v.at()) < jets.get(near).v.at().distanceToSqr(jets.get(i).v.at())) near = k;
            more[near] += jets.get(i).v.kg() * jets.get(i).seconds;
        }
        List<Emitter> young = new ArrayList<>(), even = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Jet j = jets.get(i);
            (j.young ? young : even).add(emitter(g.at, j, more[i]));
        }
        long seed = jets.getFirst().seed;
        if (!young.isEmpty()) Scene.add(Cause.CHARGE, MatterSource.of(young), g.at, g.at.y, seed).sudden();
        if (!even.isEmpty()) Scene.add(Cause.FIRE, MatterSource.of(even), g.at, g.at.y, seed + 1).piece();
    }

    /** @param more kilograms of others that go out here */
    static Emitter emitter(Vec3 from, Jet j, double more) {
        Vent v = j.v;
        double kg = v.kg() * j.seconds + more, push = Math.abs(kg) * v.speed() / Amounts.RHO * Math.signum(kg), radius = Math.sqrt(v.area() / Math.PI);
        Amounts a = Amounts.push(push * v.way().x, push * v.way().y, push * v.way().z);
        if (kg > 0) a = a.plus(Amounts.gas(kg / Amounts.RHO)).plus(Amounts.matter(kg * v.soot() * SOOT, kg * v.dust() * FINE, 0, 0))
                .plus(Amounts.heat(kg * Amounts.CP * Math.max(0, v.kelvin() - Amounts.T)));
        // born in the open before the hole: as long as it is wide, or as far as it flies in the time
        double far = Math.clamp(v.speed() * j.seconds * .5, .5, Math.max(1, 3 * radius));
        Vec3 at = v.at().subtract(from).add(v.way().scale(.6));
        return Emitter.steady(a, 0, j.seconds, Shape.jet(at.x, at.y, at.z, v.way().x * far, v.way().y * far, v.way().z * far, radius), DUST, .6, j.seed);
    }

    /** What a house gives when it is ground together (est.). */
    private static final Dust DUST = Dust.of("gas", .5, .47, .43);
}
