package ua.zentix.scene;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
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
import ua.zentix.scene.sound.Roar;

/**
 * Gas out of openings as a player hears it ({@link Vents}, {@link Roar}): each roars by what went through it when what is heard now left it. Seen it is already: the smoke engine knows every block, and what a charge gives inside leaves by the
 * same openings (jets told beside it stood apart from the house and made its cloud twice as large). Client thread.
 */
final class GasHeard {
    /** What an opening said is kept so long after it has reached the ear, ticks. */
    private static final int KEPT = 20;

    static final class Opening {
        final ArrayDeque<Vents.Said> said = new ArrayDeque<>();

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
        final Int2ObjectLinkedOpenHashMap<Opening> open = new Int2ObjectLinkedOpenHashMap<>();
        boolean over;
    }

    private final Int2ObjectLinkedOpenHashMap<Gas> all = new Int2ObjectLinkedOpenHashMap<>();
    private final Roar roar = new Roar();
    private WeakReference<ClientLevel> in = new WeakReference<>(null);

    GasHeard() {
        Running.watch(Vents.TYPE, new Running.Watcher<>() {
            @Override
            public void began(Running.Shown<List<Vents.Said>> e) {
                Gas g = new Gas();
                all.put(e.id(), g);
                for (Vents.Said s : e.state()) said(g, s);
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
            if (s != null) said(g, s);
        });
    }

    private static void said(Gas g, Vents.Said s) {
        Opening o = g.open.get(s.key());
        if (o == null) g.open.put(s.key(), o = new Opening());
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
            for (Iterator<Opening> k = g.open.values().iterator(); k.hasNext(); ) {
                Opening o = k.next();
                double way = ear.distanceTo(o.last().vent().at()) / Roar.SPEED * 20, old = now - way - KEPT;
                while (o.said.size() > 1 && second(o).said() < old) o.said.removeFirst();
                if (o.last().vent().kg() == 0 && o.last().said() < old) {
                    k.remove();
                    continue;
                }
                Vent then = at(o, now - way);
                if (then != null) sounds.add(new Roar.Source(then.at(), then));
            }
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
}
