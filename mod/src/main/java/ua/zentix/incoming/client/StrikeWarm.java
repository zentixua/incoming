package ua.zentix.incoming.client;

import net.neoforged.fml.ModList;
import ua.zentix.base.api.SiteAir;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.base.api.sound.BlastPulse;
import ua.zentix.blast.client.BlastMix;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.sound.BlastSounds;
import ua.zentix.scene.sound.Envelope;
import ua.zentix.incoming.nuclear.model.BlastLitter;
import ua.zentix.incoming.nuclear.model.ShockAtBody;
import ua.zentix.incoming.strike.WeaponType;

import java.util.List;
import java.util.Locale;

/**
 * The code of a strike's picture and sound outside the matter engine, made ready in the background at world entry, unseen and unheard: a
 * class is read, patched by the loader and defined at its first use, and Java runs a method slowly until it has run it many times. Both fell
 * into the first strike's frame. The laws of the cloud: {@code MatterGame#warm}; what asks the world: {@code StrikeRehearsal}; the
 * shaders: {@code FxLayer}.
 */
public final class StrikeWarm {
    /** Packages a landing strike runs through, without the ones other mods' classes are needed for. */
    static final List<String> PACKAGES = List.of("client.far", "client.fx", "client.fx.layer", "client.fx.particle", "client.fx.plume", "client.fx.smoke",
            "client.matter", "client.matter.source", "client.nuclear", "client.nuclear.moment", "client.sound", "nuclear", "nuclear.flash", "nuclear.model", "warhead", "util");
    /** The same of the library its cloud, sound, fires and falling pieces come from. */
    static final List<String> LIBRARY = List.of("base.api", "base.api.sound", "blast.client", "blast.law", "destruction.client", "destruction.game", "destruction.law", "destruction.run", "fire.client", "scene", "scene.sound");
    private static final String ROOT = "ua.zentix.incoming.", SHARED = "ua.zentix.", EFFECTS = "zentix_effects";

    private StrikeWarm() {}

    /** Call once per launch, off the client thread. */
    public static void run() {
        long start = System.nanoTime();
        int classes = classes();
        ua.zentix.incoming.client.fx.layer.TubeNoise.texels();
        double laws = laws();
        Incoming.LOG.info("A strike's code made ready in {} s: {} classes{}", String.format(Locale.ROOT, "%.1f", (System.nanoTime() - start) / 1e9), classes,
                Double.isNaN(laws) ? " (a law gave no number)" : "");
    }

    static boolean wanted(String name) {
        int dot = name.lastIndexOf('.');
        return dot > ROOT.length() && name.startsWith(ROOT) && PACKAGES.contains(name.substring(ROOT.length(), dot))
                || dot > SHARED.length() && name.startsWith(SHARED) && LIBRARY.contains(name.substring(SHARED.length(), dot));
    }

    /** Defines the classes without running their initializers, which may belong to the client thread; one that cannot load says so where it is used. */
    private static int classes() {
        int n = 0;
        ClassLoader loader = StrikeWarm.class.getClassLoader();
        for (String mod : List.of(Incoming.MOD_ID, EFFECTS)) for (var c : ModList.get().getModFileById(mod).getFile().getScanResult().getClasses()) {
            String name = c.clazz().getClassName();
            if (!wanted(name)) continue;
            try {
                Class.forName(name, false, loader);
                n++;
            } catch (ClassNotFoundException | LinkageError e) {
                Incoming.LOG.debug("Not made ready: {}", name, e);
            }
        }
        return n;
    }

    /** What the blast's sound and litter compute as it lands, by the weapons' own charges over the distances a strike is met at. */
    static double laws() {
        double sum = 0;
        long until = System.nanoTime() + 700_000_000L;
        for (int i = 0; i < 40 && System.nanoTime() < until; i++) {
            for (WeaponType w : WeaponType.values()) {
                BlastSource s = BlastSource.of(w, false);
                if (!(s.chargeKg() > 0) || s.chargeKg() > 2000) continue;
                double d = 15 + 12 * i;
                CloudModel m = new CloudModel(s, SiteAir.STANDARD);
                double[] light = new double[5];
                for (double t = 0.01; t < 60; t *= 1.15) {
                    m.ballLight(t, light);
                    m.emittedLight(t, light);
                    sum += m.kelvin(t) + m.radius(t) + m.height(t) + m.ballRadius(t) + m.ballHeight(t) + m.ballKelvin(t) + m.driftX(t) + m.driftZ(t) + m.handoff(t) + m.picture(t)
                            + m.cooling.sigmaH(t) + m.cooling.sigmaV(t) + m.thermal.sigmaH(t) + m.thermal.kelvin(t) + light[0];
                }
                BlastMix.Charge c = BlastSounds.charge(s);
                double pa = BlastMix.pressure(c, d), phase = BlastMix.phase(c, d);
                sum += BlastMix.at(c, d).near() + BlastMix.loudness(pa) + ShockAtBody.chemical(s.chargeKg(), s.surface(), d).hashCode() % 2;
                for (int k = 1; k < 20; k++) sum += BlastLitter.kick(20 * k, phase, 2);
                short[] track = BlastPulse.render(pa, phase, 1);
                float[] x = new float[track.length];
                for (int k = 0; k < x.length; k++) x[k] = track[k] / 32768f;
                sum += Envelope.of(x, BlastPulse.RATE).length + Envelope.energy(x, BlastPulse.RATE).length;
            }
        }
        return sum;
    }
}
