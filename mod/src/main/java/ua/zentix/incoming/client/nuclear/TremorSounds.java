package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.sound.ClientSounds;
import ua.zentix.incoming.nuclear.model.GroundTremor;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.scene.sound.AmbientLoop;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The sound of the ground before a nuclear wave and, in a mine, under it: a dull push, a rumble that grows until the front, panes and dishes of the houses round, the grit of a mine's
 * ceiling. When and how strongly the ground moves is {@link GroundTremble#now} alone, as the style shows it; how that sounds is {@link TremorLaw}. One rumble, however many
 * bursts. The body carries it: stopped ears dull it no more than the wave itself; what rattles and patters is heard through the air like everything else.
 */
final class TremorSounds {
    private static final float SLEW = .25f;
    /** The ground is the player's own: a camera farther from its eye than this (a missile's, another's) hears none, blocks. */
    private static final double OWN = 6;
    /** Ticks a clock may stand before the ground falls silent (a held or paused show). */
    private static final int STILL = 5;
    /** The body of the rumble is higher than what one hears of its lowest part from everywhere. */
    private static final double LOW = .74;

    private static final FlashSounds.Loop UNDER = loop(ModSounds.NUKE_TREMBLE_LOW::get, SoundSource.MASTER, 0, true);
    private static final FlashSounds.Loop[] BODY = {loop(ModSounds.NUKE_TREMBLE::get, SoundSource.MASTER, 0, true), loop(ModSounds.NUKE_TREMBLE::get, SoundSource.MASTER, 1, true)};
    private static final FlashSounds.Loop[] LOOSE = {loop(ModSounds.NUKE_RATTLE::get, SoundSource.BLOCKS, 0, false), loop(ModSounds.NUKE_RATTLE::get, SoundSource.BLOCKS, 1, false)};

    /** Age of each burst at the last tick, s, by its number. */
    private static final Map<Integer, Double> AGES = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /** Ground speed still ringing, m/s; how loose the ceiling still is, 0..1. */
    private static double rings, loose;
    /** How much of the ground comes to the body, followed. */
    private static double feels;
    private static int still;
    private static double clock;

    private TremorSounds() {}

    private static FlashSounds.Loop loop(java.util.function.Supplier<SoundEvent> event, SoundSource source, int side, boolean carried) {
        return new FlashSounds.Loop(() -> {
            AmbientLoop l = new AmbientLoop(event.get(), source, 1, ua.zentix.scene.sound.Quarters.seed(2, side), SLEW);
            if (carried) FlashSounds.whole(l);
            return l;
        });
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        double strong = 0, shaking = 0, panes = 0, low = 1, body = 1, covered = 0, shown = 0, open = -1;
        boolean mine = false, any = false;
        if (!AGES.isEmpty()) AGES.keySet().removeIf(id -> !ClientNuclear.knows(id));
        boolean own = mc.player != null && mc.player.getEyePosition().distanceTo(ear) < OWN;
        double touch = own ? TremorLaw.touch(height(level, mc.player.position())) : 0;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            GroundTremble.Now now = own ? a.tremble.now() : null;
            if (now == null) continue;
            if (open < 0) open = WaveInside.open(ear);
            any = true;
            GroundTremor g = now.tremor();
            double t = now.age(), last = AGES.getOrDefault(a.d.id(), Double.NaN), until = g.frontAt() - t;
            shown += t;
            AGES.put(a.d.id(), t);
            strong = Math.hypot(strong, TremorLaw.heard(g, t, open));
            shaking = Math.max(shaking, Math.max(now.first(), now.wave()));
            panes = Math.max(panes, until > 0 ? now.panes() : 0);
            mine |= now.depth() > 0;
            low = Math.min(low, TremorLaw.breath(until, open, TremorLaw.BREATH_LOW));
            body = Math.min(body, TremorLaw.breath(until, open, TremorLaw.BREATH_BODY));
            if (until <= 0) covered = open;
            if (TremorLaw.passes(last, t, g.firstAt())) push(ModSounds.NUKE_PUSH.get(), ear, -1, touch * TremorLaw.push(g.firstMps()));
            if (TremorLaw.passes(last, t, g.frontAt())) push(ModSounds.NUKE_PUSH_OVER.get(), ear, 1, touch * TremorLaw.over(g.frontMps(), open));
        }
        if (!any && rings == 0 && loose == 0 && FALLING.isEmpty()) {
            if (Foretold.rattles()) search(level, ear, true);
            else {
                homes.clear();
                scanned = 0;
            }
            clock = 0;
            silent();
            return;
        }
        still = any && shown == clock ? still + 1 : 0;
        clock = shown;
        if (still > STILL) {
            silent();
            return;
        }
        if (open < 0) open = WaveInside.open(ear);
        rings = Math.max(strong, TremorLaw.rings(rings, .05, covered));
        if (rings < 1e-5) rings = 0;
        feels += .2 * (touch - feels);
        double v = feels * TremorLaw.volume(rings, open);
        UNDER.play(ear, ear.add(0, -10, 0), LOW * v * low, 1, 1);
        Vec3 left = new Vec3(mc.gameRenderer.getMainCamera().getLeftVector());
        for (int side = 0; side < 2; side++) BODY[side].play(ear, ear.add(left.scale(side == 0 ? 10 : -10)), v * body, 1, 1);
        rattle(level, ear, any && !mine ? panes : 0, any && !mine);
        loose = Math.max(mine ? shaking : 0, loose * Math.exp(-.05 / TremorLaw.LOOSE));
        if (loose < .004) loose = 0;
        if (loose > 0 || !FALLING.isEmpty()) crumbs(level, ear);
        if (ClientNuclear.DIAG && level.getGameTime() % 10 == 0) Incoming.LOG.info("tremorSounds,{}", describe());
    }

    /** Height of the feet over the world's own ground, blocks; a craft's deck in the air is none. */
    private static double height(ClientLevel level, Vec3 feet) {
        LevelChunk c = level.getChunkSource().getChunkNow(Mth.floor(feet.x) >> 4, Mth.floor(feet.z) >> 4);
        if (c == null) return 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(Mth.floor(feet.x), Mth.floor(feet.y), Mth.floor(feet.z));
        for (int i = 0; i <= TremorLaw.OFF_GROUND; i++, m.move(0, -1, 0)) if (!c.getBlockState(m).isAir()) return Math.max(0, feet.y - m.getY() - 1);
        return TremorLaw.OFF_GROUND;
    }

    private static void push(SoundEvent event, Vec3 ear, int from, double volume) {
        if (volume < .01) return;
        SoundInstance s = new SimpleSoundInstance(event.getLocation(), SoundSource.MASTER, (float) volume, 1, RandomSource.create(0), false, 0, SoundInstance.Attenuation.NONE, ear.x, ear.y + 3 * from, ear.z, false);
        FlashSounds.whole(s);
        ClientSounds.start(s);
    }

    private static void silent() {
        UNDER.stop();
        for (int side = 0; side < 2; side++) {
            BODY[side].stop();
            LOOSE[side].stop();
        }
    }

    static void reset() {
        silent();
        AGES.clear();
        homes.clear();
        FALLING.clear();
        LANDED.clear();
        scanned = still = 0;
        rings = loose = clock = feels = 0;
    }

    // ---------------------------------------------------------------- what is loose in the houses round

    /** Panes and doors are looked for so far round the ear, blocks; cells a tick: the whole of it in half a second, once for a wave. */
    private static final int ACROSS = 16, UP = 7, SCAN = 1600, CELLS = (2 * ACROSS + 1) * (2 * ACROSS + 1) * (2 * UP + 1);
    /** Volume beside a pane at full strength, and the distance at which half of it is left, blocks. */
    private static final double RATTLE = .5, HALF = 7;
    /** So many are enough to have the nearest among them, near enough. */
    private static final int MANY = 300;
    /** What was found, and what the search now going on has found: the old stands until the new is whole. */
    private static List<BlockPos> homes = new ArrayList<>(), found = new ArrayList<>();
    @Nullable private static Vec3 from;
    private static int scanned;

    /** Looks round for them, a share a tick. */
    private static void search(ClientLevel level, Vec3 ear, boolean may) {
        if (may && (from == null || scanned == 0 || from.distanceTo(ear) > ACROSS / 2.0)) {
            // a search once begun is finished: who flies on would never see its end
            if (from == null || scanned == 0 || scanned >= CELLS) {
                from = ear;
                scanned = 0;
                found = new ArrayList<>();
            }
        }
        int wide = 2 * ACROSS + 1;
        if (may && from != null && scanned < CELLS) {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            int x0 = Mth.floor(from.x) - ACROSS, y0 = Mth.floor(from.y) - UP, z0 = Mth.floor(from.z) - ACROSS;
            // a row of cells is of two or three chunks and mostly of one block, and what is loose is a question to five tags
            LevelChunk c = null;
            int cx = Integer.MIN_VALUE, cz = Integer.MIN_VALUE;
            BlockState last = null;
            for (int i = 0; i < SCAN && scanned < CELLS; i++, scanned++) {
                m.set(x0 + scanned % wide, y0 + scanned / (wide * wide), z0 + scanned / wide % wide);
                if (m.getX() >> 4 != cx || m.getZ() >> 4 != cz) c = level.getChunkSource().getChunkNow(cx = m.getX() >> 4, cz = m.getZ() >> 4);
                if (c == null || found.size() >= MANY) continue;
                BlockState s = c.getBlockState(m);
                if (s == last) continue;
                if (loose(s)) {
                    found.add(m.immutable());
                    last = null;
                } else last = s;
            }
            if (scanned >= CELLS) homes = found;
        }
    }

    private static void rattle(ClientLevel level, Vec3 ear, double panes, boolean may) {
        search(level, ear, may);
        if (panes <= 0) {
            // led to silence, not dropped: a loop counts its pause before a new start only while it is led
            for (FlashSounds.Loop l : LOOSE) l.play(ear, ear, 0, 1, 1);
            return;
        }
        // a window that is gone rattles no more
        homes.removeIf(p -> {
            LevelChunk c = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
            return c == null || !loose(c.getBlockState(p));
        });
        // the nearest, and the nearest of those on another side
        Vec3 near = nearest(ear, null), other = near == null ? null : nearest(ear, near);
        Vec3[] at = {near, other};
        for (int i = 0; i < 2; i++) {
            Vec3 p = at[i];
            if (p == null) LOOSE[i].play(ear, ear, 0, 1, 1);
            else LOOSE[i].play(ear, p, RATTLE * panes / (1 + p.distanceTo(ear) / HALF), 1, 1);
        }
    }

    private static boolean loose(BlockState s) {
        return !s.isAir() && (s.is(Tags.Blocks.GLASS_PANES) || s.is(Tags.Blocks.GLASS_BLOCKS) || s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS) || s.is(BlockTags.FLOWER_POTS));
    }

    @Nullable
    private static Vec3 nearest(Vec3 ear, @Nullable Vec3 but) {
        BlockPos best = null;
        Vec3 side = but == null ? null : but.subtract(ear).normalize();
        double least = Double.POSITIVE_INFINITY;
        for (int i = 0, n = homes.size(); i < n; i++) {
            BlockPos p = homes.get(i);
            double x = p.getX() + .5 - ear.x, y = p.getY() + .5 - ear.y, z = p.getZ() + .5 - ear.z, far = x * x + y * y + z * z;
            if (far >= least || side != null && x * side.x + y * side.y + z * side.z > .5 * Math.sqrt(far)) continue;
            least = far;
            best = p;
        }
        return best == null ? null : Vec3.atCenterOf(best);
    }

    // ---------------------------------------------------------------- the ceiling of a mine

    /** A crumb falls so far round the ear, blocks; at once so many are heard. */
    private static final double ROOM = 6;
    private static final int VOICES = 14;
    private static final float CRUMB = .9f;
    private static final int LOOKS = 8;

    /** Crumbs that have come loose and are still falling: where they land, and in how many ticks. */
    private record Falling(Vec3 at, int due, float volume) {}

    private static final List<Falling> FALLING = new ArrayList<>();
    private static final List<SoundInstance> LANDED = new ArrayList<>();
    private static int ticks;

    private static void crumbs(ClientLevel level, Vec3 ear) {
        ticks++;
        Minecraft mc = Minecraft.getInstance();
        LANDED.removeIf(s -> !mc.getSoundManager().isActive(s));
        double due = TremorLaw.CRUMBS * loose / 20;
        for (int n = (int) due + (RANDOM.nextDouble() < due - (int) due ? 1 : 0); n > 0; n--) {
            // a gallery is narrow: most columns round the ear are rock
            Vec3 under = null;
            for (int i = 0; i < LOOKS && under == null; i++) under = room(level, ear);
            Falling f = under == null ? null : crumb(level, under);
            if (f != null) FALLING.add(f);
        }
        for (var it = FALLING.iterator(); it.hasNext(); ) {
            Falling f = it.next();
            if (ticks < f.due) continue;
            it.remove();
            if (LANDED.size() >= VOICES) continue;
            SoundInstance s = new SimpleSoundInstance(ModSounds.NUKE_CRUMBS.get(), SoundSource.BLOCKS, f.volume, .9f + .2f * RANDOM.nextFloat(), RandomSource.create(RANDOM.nextLong()), f.at.x, f.at.y, f.at.z);
            mc.getSoundManager().play(s);
            LANDED.add(s);
        }
    }

    /** A place in the dark air near the ear, at its height; null: rock there, or the sky. */
    @Nullable
    private static Vec3 room(ClientLevel level, Vec3 ear) {
        Vec3 p = ear.add(ROOM * (2 * RANDOM.nextDouble() - 1), 0, ROOM * (2 * RANDOM.nextDouble() - 1));
        BlockPos b = BlockPos.containing(p);
        LevelChunk c = level.getChunkSource().getChunkNow(b.getX() >> 4, b.getZ() >> 4);
        return c == null || !c.getBlockState(b).isAir() || level.getBrightness(LightLayer.SKY, b) > 0 ? null : p;
    }

    /** One crumb off the ceiling over {@code p}, if it is loose enough ({@link GroundTremble#looseness}: earth and rock, nothing built), down to the floor under it. */
    @Nullable
    private static Falling crumb(ClientLevel level, Vec3 p) {
        BlockPos.MutableBlockPos m = BlockPos.containing(p).mutable();
        LevelChunk c = level.getChunkSource().getChunkNow(m.getX() >> 4, m.getZ() >> 4);
        if (c == null) return null;
        int up = 0, down = 0;
        while (up < 8 && c.getBlockState(m.move(0, 1, 0)).isAir()) up++;
        // rock gives fewer, but it gives
        if (up == 8 || RANDOM.nextDouble() >= Math.sqrt(GroundTremble.looseness(c.getBlockState(m)))) return null;
        m.setY(Mth.floor(p.y));
        while (down < 8 && c.getBlockState(m.move(0, -1, 0)).isAir()) down++;
        double fall = up + down + 1;
        float v = CRUMB * (float) Math.pow(10, -14 * Math.pow(RANDOM.nextDouble(), .7) / 20);
        return new Falling(new Vec3(p.x, m.getY() + 1, p.z), ticks + (int) Math.round(20 * Math.sqrt(2 * fall / 9.8)), v);
    }

    static String describe() {
        return String.format(Locale.ROOT, "ground %.4f m/s under %.2f body %.2f %.2f rattle %.2f %.2f of %d loose %.2f falling %d landed %d", rings, UNDER.volume(), BODY[0].volume(), BODY[1].volume(), LOOSE[0].volume(), LOOSE[1].volume(), homes.size(),
                loose, FALLING.size(), LANDED.size());
    }
}
