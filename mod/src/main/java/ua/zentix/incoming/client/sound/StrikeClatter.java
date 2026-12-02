package ua.zentix.incoming.client.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.incoming.sound.Spectra;
import ua.zentix.incoming.sound.Spectrum;

import java.util.ArrayList;
import java.util.List;

/**
 * Conventional strike destruction at the listener through the nuclear strike's mechanism ({@link Clatter}): glass a
 * charge's wave broke ({@code warhead.Shatter}), the material a collapse dropped ({@code warhead.StrikeCollapse}) and
 * debris pieces landing ({@code entity.DebrisEntity}). Each source's sound power is the clatter law ({@link Clatter#watts});
 * arrivals at the ear sum by power into quarters, so a missile's hundreds of windows or a salvo's collapses take a
 * bounded number of channels. Volume up to the conventional ceiling ({@link Sources#GLASS}).
 */
public final class StrikeClatter {
    /** Recording and source of each kind, in {@link Clatter}'s kind order. */
    private static final Sources.Source[] SOURCES = {Sources.GLASS, Sources.CLATTER, Sources.LANDING, Sources.LANDING_METAL};
    private static final Clatter CLATTER = new Clatter(spectra());
    private static final List<Clatter.Play> PLAYS = new ArrayList<>();
    /** Own clock, client ticks: events start on it, {@link Clatter} measures travel on it. */
    private static long ticks;

    private StrikeClatter() {}

    private static Spectrum[] spectra() {
        Spectrum[] s = new Spectrum[SOURCES.length];
        for (int i = 0; i < s.length; i++) s[i] = SOURCES[i].spectrum();
        return s;
    }

    /** Glass or a landing piece from the server ({@link S2C.Clatter}), sounding from now at its position. */
    public static void add(S2C.Clatter p) {
        add(p.pos(), p.kind(), p.kg(), p.speed(), p.height());
    }

    /**
     * Material a collapse dropped ({@code S2C.Collapse}): {@code kg} falling {@code fall} m onto what stands below, from now at
     * {@code pos}.
     */
    public static void collapse(Vec3 pos, double kg, double fall) {
        add(pos, Clatter.DEBRIS, kg, 0, fall);
    }

    static void add(Vec3 pos, int kind, double kg, double speed, double height) {
        if (!(kg > 0) || kind < 0 || kind >= SOURCES.length) return;
        double watts = Clatter.watts(kg, speed, height);
        CLATTER.add(new Clatter.Event(pos.x, pos.y, pos.z, ticks, Sources.lw(watts), Clatter.seconds(height), kind));
    }

    /** Arrivals at the ear play: each quarter's kind recording at the volume of its summed level. */
    static void tick() {
        ticks++;
        if (CLATTER.idle()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        PLAYS.clear();
        CLATTER.tick(ticks, ear.x, ear.y, ear.z, ua.zentix.incoming.util.Air.weather(level), PLAYS);
        for (Clatter.Play play : PLAYS) {
            Sources.Source s = SOURCES[play.kind()];
            float v = Clatter.volume(play, s.fileLufs(), s.ceilingLufs());
            if (v > 0) ClientSounds.atEar(event(play.kind()), new Vec3(play.x(), play.y(), play.z()), v, 1);
        }
        PLAYS.clear();
    }

    private static SoundEvent event(int kind) {
        return switch (kind) {
            case Clatter.GLASS -> ModSounds.NUKE_GLASS.get();
            case Clatter.DEBRIS -> ModSounds.DEBRIS_FALL.get();
            case Clatter.LANDING -> ModSounds.DEBRIS_LAND.get();
            default -> ModSounds.DEBRIS_LAND_METAL.get();
        };
    }

    /** World left, engine restarted or replay seek: nothing pending sounds. */
    static void reset() {
        CLATTER.clear();
        PLAYS.clear();
    }

}
