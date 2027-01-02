package ua.zentix.incoming.client.sound;

import ua.zentix.scene.sound.EchoMix;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.scene.sound.Ear;
import ua.zentix.scene.sound.Envelope;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.scene.sound.Quarters;
import ua.zentix.scene.sound.Rumble;
import ua.zentix.incoming.client.nuclear.Deafness;
import ua.zentix.incoming.nuclear.model.HearingModel;
import ua.zentix.incoming.strike.WeaponSpec;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sounds built by tools/build_sounds.py match the code: each ModSounds event is in sounds.json; every file exists
 * and is mono (Minecraft spatializes only mono; stereo would play "inside the head"); recording credits live
 * beside the sounds.
 */
class SoundAssetsTest {
    private static final String ASSETS = "/assets/incoming/";
    /** Angles of one explosion: the option selects one seed, so there are equal numbers of options. */
    private static final List<String> PERSPECTIVES = List.of("explosion.near", "explosion.mid", "explosion.far");
    /** Explosions are played at the tick of the arrival of the front: the files are parsed in advance, without delay on the first sound. */
    private static final List<String> PRELOAD = List.of("explosion.near", "explosion.mid", "explosion.far", "explosion.low");

    @Tag("manual")
    @Test
    void craterFireHasNoBakedFadeOrSilentLoopBoundary() throws IOException {
        for (String file : files("blast.fire")) {
            float[][] pcm = new float[1][];
            int rate = Envelope.read(open(file), pcm);
            float[] envelope = Envelope.of(pcm[0], rate);
            double peak = java.util.stream.IntStream.range(0, envelope.length).mapToDouble(i -> envelope[i]).max().orElseThrow();
            assertTrue(pcm[0].length >= 10 * rate, file + ": a varied recording, not a short repeated grain");
            int window = rate / 5;
            for (int start : new int[]{0, pcm[0].length - window}) {
                double ms = 0;
                for (int i = start; i < start + window; i++) ms += pcm[0][i] * pcm[0][i];
                assertTrue(10 * Math.log10(ms / window) > -35, file + ": audible at both sides of the loop seam");
            }
            assertTrue(Envelope.lufs(envelope[envelope.length - 1]) > Envelope.lufs(peak) - 12,
                    file + ": the model controls extinction; no five-second fade baked into the recording");
        }
    }

    /** A nuke's recordings are decoded ahead take by take ({@code NukeSounds.COMING}): each take has a seed that picks it. */
    @Test
    void everyTakeHasItsSeed() throws IOException {
        for (String event : List.of("nuke.front_near", "nuke.tremble_low", "nuke.crumbs")) {
            int n = files(event).size();
            for (int q = 0; q < n; q++) assertEquals(q, net.minecraft.util.RandomSource.create(Quarters.seed(n, q)).nextInt(n), event);
        }
    }

    /**
     * Loops of the roar of fires ({@link Quarters}) add up in power in the ear only if their sounds are incoherent for any
     *  difference in starts: each quarter has its own version of {@code blast.fire} - its own piece of the recording 483323, and not a shift of one record
     *  (the shifts are coherent when the difference in the starts of the loops coincides with a shift). One recording in two loops started in one tick,
     *  added up in amplitude: the fire between them was 2 dB louder than the sum of the powers (review R8, OpenAL loopback). Check
     *  - on the sound of the files themselves, on all shifts in a circle in full frequency: the largest |ρ| ≤ 0,05 (for two independent noises with
     *  this spectrum on 12 s - about 0,02), with simultaneous start ≤ 0,02; fire in the middle between two quarters - a pair of
     *  loops with volumes {@link Quarters} against the same power in one loop. The average volume of the loops is the same and is equal to
     * , according to which the client leads them to the law ({@code Spectra.BLAST_FIRE_LUFS}): the powers of the quarters are equal.
     */
    @Tag("manual")
    @Test
    void craterFireLoopsAreIncoherent() throws IOException {
        List<String> files = files("blast.fire");
        assertEquals(Quarters.N, files.size(), "according to the quarter option");
        for (String event : List.of("blast.fire", "blast.rumble")) {
            int n = files(event).size();
            Set<Integer> picked = new HashSet<>();
            for (int q = 0; q < Quarters.N; q++) {
                int got = net.minecraft.util.RandomSource.create(Quarters.seed(n, q)).nextInt(n);
                assertEquals(q % n, got, event + ": quarter " + q + " takes his option");
                picked.add(got);
            }
            assertEquals(Quarters.N, picked.size(), event + ": quarters have different options");
        }
        float[][] loops = new float[files.size()][];
        for (int i = 0; i < loops.length; i++) {
            float[][] pcm = new float[1][];
            int rate = Envelope.read(open(files.get(i)), pcm);
            loops[i] = pcm[0];
            assertEquals(ua.zentix.incoming.sound.Spectra.BLAST_FIRE_LUFS, loopLoudness(loops[i], rate), 0.3, files.get(i) + ": medium loop volume, LUFS");
        }
        int n = loops[0].length, size = Integer.highestOneBit(2 * n - 1) << 1;
        double[][] re = new double[loops.length][], im = new double[loops.length][];
        double[] energy = new double[loops.length];
        for (int i = 0; i < loops.length; i++) {
            assertEquals(n, loops[i].length, "loops of the same length");
            re[i] = new double[size];
            im[i] = new double[size];
            for (int t = 0; t < n; t++) {
                re[i][t] = loops[i][t];
                energy[i] += (double) loops[i][t] * loops[i][t];
            }
            EchoMix.fft(re[i], im[i], false);
        }
        Quarters mid = new Quarters();
        mid.add(Math.PI / 4, Loudness.REF, 1, 1);
        double ga = mid.volume(0, Loudness.Law.QUARTER, Loudness.ENGINE_LUFS), gb = mid.volume(1, Loudness.Law.QUARTER, Loudness.ENGINE_LUFS);
        for (int i = 0; i < loops.length; i++) {
            for (int j = i + 1; j < loops.length; j++) {
                double[] cr = new double[size], ci = new double[size];
                for (int k = 0; k < size; k++) {
                    cr[k] = re[i][k] * re[j][k] + im[i][k] * im[j][k];
                    ci[k] = im[i][k] * re[j][k] - re[i][k] * im[j][k];
                }
                EchoMix.fft(cr, ci, true);
                double norm = Math.sqrt(energy[i] * energy[j]), start = cr[0] / norm, worst = 0;
                // shift τ in a circle: linear shifts τ and τ − n
                for (int tau = 0; tau < n; tau++) worst = Math.max(worst, Math.abs(cr[tau] + (tau == 0 ? 0 : cr[size + tau - n])) / norm);
                // fire between quarters: loops i and j with volumes ga and gb against the same power in one loop
                double one = (ga * ga + gb * gb) * (energy[i] + energy[j]) / 2, together = ga * ga * energy[i] + gb * gb * energy[j];
                double pair = 10 * Math.log10((together + 2 * ga * gb * worst * norm) / one);
                System.out.printf(java.util.Locale.ROOT, "blast.fire %d+%d: rho %+.4f at one start, max %.4f over all start offsets; pair vs one loop up to %+.3f dB%n",
                        i + 1, j + 1, start, worst, pair);
                assertTrue(Math.abs(start) <= 0.02, files.get(i) + " + " + files.get(j) + ": with simultaneous start |ρ| " + start);
                assertTrue(worst <= 0.05, files.get(i) + " + " + files.get(j) + ": at the worst start shift |ρ| " + worst);
                assertEquals(0, pair, 0.25, files.get(i) + " + " + files.get(j) + ": pair versus single loop, dB");
            }
        }
    }

    /** Average volume of event options {@code event} (average of the power of their average volumes), LUFS. */
    static double loopMean(String event) throws IOException {
        double sum = 0;
        List<String> files = files(event);
        for (String file : files) {
            float[][] pcm = new float[1][];
            int rate = Envelope.read(open(file), pcm);
            sum += Math.pow(10, loopLoudness(pcm[0], rate) / 10);
        }
        return 10 * Math.log10(sum / files.size());
    }

    /** Average volume of the entire loop (BS.1770: K-filter accelerated by the tail of the loop), LUFS. */
    private static double loopLoudness(float[] x, int rate) {
        double[] y = new double[x.length + rate];
        for (int i = 0; i < rate; i++) y[i] = x[x.length - rate + i];
        for (int i = 0; i < x.length; i++) y[rate + i] = x[i];
        Envelope.kWeight(y, rate);
        double ms = 0;
        for (int i = rate; i < y.length; i++) ms += y[i] * y[i];
        return -0.691 + 10 * Math.log10(ms / x.length);
    }

    /** Event variant files {@code event} to sounds.json. */
    private static List<String> files(String event) throws IOException {
        JsonObject json = JsonParser.parseReader(new InputStreamReader(open(ASSETS + "sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        List<String> out = new java.util.ArrayList<>();
        for (JsonElement s : json.getAsJsonObject(event).getAsJsonArray("sounds")) {
            String name = s.isJsonObject() ? s.getAsJsonObject().get("name").getAsString() : s.getAsString();
            out.add("/assets/" + name.replace(":", "/sounds/") + ".ogg");
        }
        return out;
    }

    /** The blast library's own: {@code BlastSound} plays them. */
    @Test
    void explosionsOfTheLibraryAreWhole() throws IOException {
        JsonObject json = JsonParser.parseReader(new InputStreamReader(open("/assets/zentix_effects/sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        for (String p : PRELOAD) {
            for (JsonElement s : json.getAsJsonObject(p).getAsJsonArray("sounds")) {
                String name = s.getAsJsonObject().get("name").getAsString();
                try (InputStream in = open("/assets/zentix_effects/sounds/" + name.substring("zentix_effects:".length()) + ".ogg")) {
                    assertEquals(1, vorbisChannels(in.readNBytes(4096)), name + ": channels");
                }
            }
        }
        for (String p : PERSPECTIVES) {
            assertEquals(variants(json, PERSPECTIVES.get(0)), variants(json, p), "the options for angles are equal: " + p);
            for (JsonElement s : json.getAsJsonObject(p).getAsJsonArray("sounds")) {
                assertTrue(!s.isJsonObject() || !s.getAsJsonObject().has("weight"), p + ": weights are equal - otherwise the seed will select different records");
            }
        }
        for (String p : PRELOAD) {
            for (JsonElement s : json.getAsJsonObject(p).getAsJsonArray("sounds")) {
                assertTrue(s.isJsonObject() && s.getAsJsonObject().has("preload") && s.getAsJsonObject().get("preload").getAsBoolean(), p + ": preload");
            }
        }
    }

    /**
     * After the hit a blast only sinks, in every band: one charge gives one wave, and what follows is the land giving it back. The recording of a mine
     * going off row after row held 20-40 Hz above its own hit for four seconds, seven for a 250 kg charge, which plays it slower.
     */
    @Test
    void aBlastSinksAfterItsHit() throws IOException {
        // dB a second from the hit, asked two seconds after it; the slowest recording of one charge sinks by 2.9
        double slowest = 2;
        int[][] bands = {{20, 80}, {80, 160}, {160, 1000}};
        JsonObject json = JsonParser.parseReader(new InputStreamReader(open("/assets/zentix_effects/sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        for (String p : List.of("explosion.near", "explosion.mid", "explosion.far", "explosion.low")) {
            for (JsonElement s : json.getAsJsonObject(p).getAsJsonArray("sounds")) {
                String name = s.getAsJsonObject().get("name").getAsString();
                float[][] pcm = new float[1][];
                int rate = Envelope.read(open("/assets/zentix_effects/sounds/" + name.substring("zentix_effects:".length()) + ".ogg"), pcm);
                // sixteen samples in one: nothing above 1 kHz is asked
                float[] x = new float[pcm[0].length / 16];
                for (int i = 0; i < x.length * 16; i++) x[i / 16] += pcm[0][i] / 16;
                rate /= 16;
                int half = rate / 2, windows = x.length / half, size = Integer.highestOneBit(2 * half - 1);
                double[][] level = new double[windows][bands.length];
                for (int w = 0; w < windows; w++) {
                    double[] re = new double[size], im = new double[size];
                    for (int i = 0; i < half; i++) re[i] = x[w * half + i] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / half));
                    EchoMix.fft(re, im, false);
                    for (int b = 0; b < bands.length; b++) {
                        double e = 0;
                        for (int i = bands[b][0] * size / rate; i < bands[b][1] * size / rate; i++) e += re[i] * re[i] + im[i] * im[i];
                        level[w][b] = 10 * Math.log10(e + 1e-15);
                    }
                }
                for (int b = 0; b < bands.length; b++) {
                    double hit = Math.max(level[0][b], level[1][b]);
                    for (int w = 4; w < windows; w++) {
                        double t = w * 0.5, sunk = hit - level[w][b];
                        assertTrue(sunk >= slowest * t, String.format(java.util.Locale.ROOT, "%s: %d-%d Hz %.1f s after the hit only %.1f dB below it",
                                name, bands[b][0], bands[b][1], t, sunk));
                    }
                }
            }
        }
    }

    /** And it dies away: cut and faded out while it still rolled, it ended as if a door were shut, sooner for a small charge, which plays it nearly twice as fast. */
    @Test
    void aBlastDiesAway() throws IOException {
        JsonObject json = JsonParser.parseReader(new InputStreamReader(open("/assets/zentix_effects/sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        for (String p : List.of("explosion.near", "explosion.mid", "explosion.far", "explosion.low")) {
            for (JsonElement s : json.getAsJsonObject(p).getAsJsonArray("sounds")) {
                String name = s.getAsJsonObject().get("name").getAsString();
                float[][] pcm = new float[1][];
                int quarter = Envelope.read(open("/assets/zentix_effects/sounds/" + name.substring("zentix_effects:".length()) + ".ogg"), pcm) / 4;
                double was = 0;
                for (int q = 0; q == 0 || was > -50; q++) {
                    assertTrue((q + 1) * quarter <= pcm[0].length, name + " ends at " + was + " dB");
                    double e = 0;
                    for (int i = q * quarter; i < (q + 1) * quarter; i++) e += pcm[0][i] * pcm[0][i];
                    double is = 10 * Math.log10(e / quarter + 1e-15);
                    assertTrue(q == 0 || was - is < 8.5, String.format(java.util.Locale.ROOT, "%s: %.1f dB less within a quarter of a second at %.2f s", name, was - is, q / 4.));
                    was = is;
                }
            }
        }
    }

    @Test
    void everyEventHasMonoFiles() throws IOException {
        JsonObject json = JsonParser.parseReader(new InputStreamReader(open(ASSETS + "sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        for (var e : json.entrySet()) {
            var sounds = e.getValue().getAsJsonObject().getAsJsonArray("sounds");
            assertTrue(sounds.size() > 0, e.getKey());
            for (JsonElement s : sounds) {
                String name = s.isJsonObject() ? s.getAsJsonObject().get("name").getAsString() : s.getAsString();
                // the game's own file by reference: not in our jar
                if (name.startsWith("minecraft:")) continue;
                String file = "/assets/" + name.replace(":", "/sounds/") + ".ogg";
                try (InputStream in = open(file)) {
                    assertEquals(1, vorbisChannels(in.readNBytes(4096)), file + ": channels");
                }
            }
        }
        Set<String> registered = new HashSet<>();
        Matcher m = Pattern.compile("register\\(\"([a-z0-9_.]+)\"\\)")
                .matcher(Files.readString(Path.of("src/main/java/ua/zentix/incoming/registry/ModSounds.java")));
        while (m.find()) registered.add(m.group(1));
        assertTrue(registered.size() > 30);
        assertEquals(registered, json.keySet(), "events ModSounds and sounds.json");
        try (InputStream in = open(ASSETS + "sounds/credits.txt")) {
            assertTrue(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("freesound.org"));
        }
    }

    /**
     * Shahed loop - motor at rated speed at its speed: the strongest tone - shaft MD-550 ({@code
     * WeaponSpec.DRONE_PISTON}: 7500 rpm - 125 Hz, screw directly on the shaft). For 3.5.0, the recording was accelerated three times to 250 Hz -
     * , together with the tone, the resonances of the body and exhaust (“flies”, sample P 21.10.2026) went up.
     */
    @Test
    void shahedLoopSoundsAtTheShaftOrder() throws IOException {
        float[] x;
        int rate;
        try (InputStream in = open(ASSETS + "sounds/drone_engine.ogg"); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
            rate = (int) ogg.getFormat().getSampleRate();
            FloatArrayList samples = new FloatArrayList();
            while (ogg.readChunk(samples::add)) {
                // the whole loop
            }
            x = samples.toFloatArray();
        }
        // average spectrum of windows according to 2¹⁵ sample (~0,74 s): 1,35 Hz per band
        int n = 1 << 15;
        double[] power = new double[n / 2];
        for (int s = 0; s + n <= x.length; s += n / 2) {
            double[] re = new double[n], im = new double[n];
            for (int i = 0; i < n; i++) re[i] = x[s + i] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / n));
            EchoMix.fft(re, im, false);
            for (int i = 0; i < n / 2; i++) power[i] += re[i] * re[i] + im[i] * im[i];
        }
        int lo = (int) (40.0 * n / rate), best = lo;
        for (int i = lo; i < (int) (1200.0 * n / rate); i++) if (power[i] > power[best]) best = i;
        double shaft = WeaponSpec.DRONE_PISTON.rpm() / 60;
        assertEquals(shaft, best * (double) rate / n, shaft * 0.03, "the strongest tone of the loop is the shaft");
    }

    /**
     * Files of motors and launches - the volume at which the client expects them ({@link Loudness#MOTOR_LUFS} for events
     * {@code MOTOR} assembly, {@link EngineSound#ROCKET_LAUNCH_LUFS} for launch rail exit of an MLRS projectile, {@link Loudness#ENGINE_LUFS} for
     *  clap of a compartment and catapult): the file is quieter than the calculation - the volume rests on it earlier ceiling, and
     *  sounds the same louder (3.5.0: the impact of igniting the rocket and SAM is closer ~45 m to the launcher). The measure is the highest instantaneous
     *  volume EBU R128, at the hinges - in a circle, as in an assembly.
     */
    @Tag("manual")
    @Test
    void motorFilesAtTheirLoudness() throws IOException {
        JsonObject json = JsonParser.parseReader(new InputStreamReader(open(ASSETS + "sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        Matcher m = Pattern.compile("(?ms)^MOTOR = \\{(.*?)}").matcher(Files.readString(Path.of("../tools/build_sounds.py")));
        assertTrue(m.find(), "MOTOR to build_sounds.py");
        Set<String> motor = new HashSet<>();
        Matcher q = Pattern.compile("\"([a-z.]+)\"").matcher(m.group(1));
        while (q.find()) motor.add(q.group(1));
        assertTrue(motor.contains("launch.booster") && motor.contains("booster.engine") && motor.size() > 15, "MOTOR: " + motor);
        Set<String> oneShots = Set.of("launch.booster", "rocket.launch", "booster.separate", "loiter.launch", "sam.launch");
        Set<String> checked = new HashSet<>(motor);
        checked.addAll(oneShots);
        for (String ev : checked) {
            double want = motor.contains(ev) ? ev.equals("rocket.launch") ? EngineSound.ROCKET_LAUNCH_LUFS : Loudness.MOTOR_LUFS : Loudness.ENGINE_LUFS;
            for (JsonElement s : json.getAsJsonObject(ev).getAsJsonArray("sounds")) {
                String name = s.isJsonObject() ? s.getAsJsonObject().get("name").getAsString() : s.getAsString();
                String file = "/assets/" + name.replace(":", "/sounds/") + ".ogg";
                double got = momentaryMax(file, !oneShots.contains(ev));
                assertEquals(want, got, 0.5, file + ": volume, LUFS");
            }
        }
    }

    /**
     * The ear ringing as played: the tinnitus loop at its loudest ring ({@link HearingModel#ringing} at any dose, through
     * {@link Deafness#RINGING}) stays under the quietest ambience the player hears ({@link Loudness#AMBIENCE_DAY_LUFS}, the
     * same file-level measure): a soft ring heard only in quiet, never over the background.
     */
    @Test
    void ringingPlaysUnderTheQuietAmbience() throws IOException {
        double file = momentaryMax(ASSETS + "sounds/nuke_tinnitus.ogg", true);
        double loudest = file + 20 * Math.log10(Deafness.RINGING) + 20 * Math.log10(HearingModel.ringing(1000));
        System.out.printf(java.util.Locale.ROOT, "RINGING file %.1f LUFS, loudest ring plays %.1f LUFS, day ambience %.1f%n", file, loudest,
                Loudness.AMBIENCE_DAY_LUFS);
        assertTrue(loudest <= Loudness.AMBIENCE_DAY_LUFS, () -> "loudest ring " + loudest + " LUFS over the day ambience " + Loudness.AMBIENCE_DAY_LUFS);
    }

    /**
     * Explosion hum loops ({@link Rumble}): optionally a quarter around the ear, each at the volume at which the client
     *  drives the hum ({@link BlastSounds#RUMBLE_LUFS}); evenness (RMS of instantaneous loudness ≤ 1 dB) is checked by the assembly.
     */
    @Tag("manual")
    @Test
    void rumbleLoopsAtTheirLoudness() throws IOException {
        JsonObject json = JsonParser.parseReader(new InputStreamReader(open(ASSETS + "sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(Rumble.QUADRANTS, variants(json, "blast.rumble"));
        for (JsonElement s : json.getAsJsonObject("blast.rumble").getAsJsonArray("sounds")) {
            String name = s.isJsonObject() ? s.getAsJsonObject().get("name").getAsString() : s.getAsString();
            String file = "/assets/" + name.replace(":", "/sounds/") + ".ogg";
            assertEquals(Ear.RUMBLE_LUFS, momentaryMax(file, true), 0.5, file + ": volume, LUFS");
        }
    }

    /**
     * The sound of the mod in the world is only according to the law of source and path ({@code Loudness}, {@code BlastMix}, {@code Sources}): not a single
     *  vanilla playback with volume by eye (the volume is greater than 1 for Minecraft - the range of 16 blocks per unit). So
     * 3.4.1 played the roar of fire in the crater with a volume of 5 to 90 blocks: the tail of the explosion in 50 m - 135 dBA-equivalent, louder than a
     *  jet engine, although the fire ~2 MW there ~80 dB. UI-sounds without a place ({@code forUI}) do not count.
     * An event in a variable or its own wrapper is not caught by this search; The client does not have a wrapper with manual volume
     *  ({@code ClientSounds.at} has been removed).
     * One exception, by name: the crumbs off a mine's ceiling in a nuclear tremble. Their spread of 14 dB is chosen for the scene (presentation): by the law a
     * hundred times the rock is 5 dB. The middle one is 2 to 4 dB under what the law gives 10 g at 2 to 8 blocks, where they fall; none passes volume 1.
     */
    @Tag("manual")
    @Test
    void worldSoundsHaveNoHandVolume() throws IOException {
        String crumbs = "SoundInstance s = new SimpleSoundInstance(ModSounds.NUKE_CRUMBS.get(), SoundSource.BLOCKS, f.volume,";
        int exceptions = 0;
        Pattern hand = Pattern.compile("(playSound|playLocalSound|playSeededSound|new SimpleSoundInstance|SimpleSoundInstance\\.forAmbientAddition)\\(");
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (Path f : (Iterable<Path>) files.filter(x -> x.toString().endsWith(".java"))::iterator) {
                // by operators, not by lines: a call divided into lines is also
                for (String st : Files.readString(f).split(";")) {
                    if (f.endsWith("nuclear/TremorSounds.java") && st.strip().startsWith(crumbs)) {
                        exceptions++;
                        continue;
                    }
                    assertTrue(!(st.contains("ModSounds.") && hand.matcher(st).find()), f + ": sound mod volume by eye - " + st.strip());
                }
            }
        }
        assertEquals(1, exceptions, "the one exception is there no more: take it out of this test");
    }

    /**
     * One-shots played once per event hold one event: a Grad launch one rocket's exit, not the recorded ripple's next; a SAM
     * launch one ignition, fallen 10 dB by 1 s so the moving motor's loop carries the roar from the missile; a debris landing
     * one hit.
     */
    @Tag("manual")
    @Test
    void oneShotsHoldOneEvent() throws IOException {
        // the next tube exit shows in 2–8 kHz (the ripple's roar masks it broadband): as build_sounds.py single()
        for (String file : files("rocket.launch")) assertEquals(-1, secondEvent(file, 2000, 8000, 0.025, 0.1, 6, 10), file + ": a second rocket at s");
        for (String file : files("sam.launch")) {
            assertEquals(-1, secondEvent(file, 0, 0, 0.1, 0.15, 10, 6), file + ": a second ignition at s");
            double[] e = levels(file, 0, 0, 0.1);
            double top = java.util.Arrays.stream(e).max().orElseThrow(), late = java.util.Arrays.stream(e, 10, e.length).max().orElse(-200);
            assertTrue(late <= top - 10, file + ": " + (late - top) + " dB after 1 s");
        }
        for (String event : List.of("debris.land", "debris.land_metal"))
            for (String file : files(event)) assertEquals(-1, secondEvent(file, 0, 0, 0.01, 0.05, 9, 6), file + ": a second hit at s");
    }

    /** Levels of {@code file} in {@code step}-second windows, dB re full scale; in band {@code lo}–{@code hi} Hz if {@code hi} > 0. */
    private static double[] levels(String file, double lo, double hi, double step) throws IOException {
        float[][] pcm = new float[1][];
        int rate = Envelope.read(open(file), pcm);
        double[] x = new double[pcm[0].length];
        for (int i = 0; i < x.length; i++) x[i] = pcm[0][i];
        if (hi > 0) {
            biquad(x, rate, lo, true);
            biquad(x, rate, hi, false);
        }
        int w = (int) (step * rate), n = x.length / w;
        double[] e = new double[n];
        for (int k = 0; k < n; k++) {
            double ms = 0;
            for (int i = k * w; i < (k + 1) * w; i++) ms += x[i] * x[i];
            e[k] = 10 * Math.log10(ms / w + 1e-24);
        }
        return e;
    }

    /** Second-order Butterworth high- or low-pass at {@code f} Hz in place (RBJ cookbook, Q = 1/√2). */
    private static void biquad(double[] x, int rate, double f, boolean high) {
        double w0 = 2 * Math.PI * f / rate, c = Math.cos(w0), al = Math.sin(w0) / Math.sqrt(2), a0 = 1 + al;
        double b0 = (high ? 1 + c : 1 - c) / 2 / a0, b1 = (high ? -(1 + c) : 1 - c) / a0, b2 = b0, a1 = -2 * c / a0, a2 = (1 - al) / a0;
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
        for (int i = 0; i < x.length; i++) {
            double y = b0 * x[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x[i];
            y2 = y1;
            y1 = y;
            x[i] = y;
        }
    }

    /**
     * Time of a second event in {@code file} (band {@code lo}–{@code hi} Hz if {@code hi} > 0), s, or −1: past {@code after} s,
     * a window that rose {@code rise} dB over the three
     * before it to within {@code near} dB of the loudest.
     */
    private static double secondEvent(String file, double lo, double hi, double step, double after, double rise, double near)
            throws IOException {
        double[] e = levels(file, lo, hi, step);
        double top = java.util.Arrays.stream(e).max().orElseThrow();
        for (int k = Math.max(3, (int) Math.round(after / step)); k < e.length; k++) {
            double before = Math.min(e[k - 1], Math.min(e[k - 2], e[k - 3]));
            if (e[k] - before >= rise && e[k] >= top - near) return k * step;
        }
        return -1;
    }

    /** The highest instantaneous volume of the file (BS.1770: K filter, window 400 ms through 100 ms), LUFS; loop - in a circle. */
    static double momentaryMax(String file, boolean loop) throws IOException {
        float[] x;
        int rate;
        try (InputStream in = open(file); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
            rate = (int) ogg.getFormat().getSampleRate();
            FloatArrayList samples = new FloatArrayList();
            while (ogg.readChunk(samples::add)) {
                // whole file
            }
            x = samples.toFloatArray();
        }
        int n = x.length, w = (int) (0.4 * rate), h = rate / 10;
        // loop: the filter is dispersed by the tail of the loop, the windows go through the seam
        int pre = loop ? Math.min(n, rate) : 0;
        double[] y = new double[pre + n + (loop ? w : 0)];
        for (int i = 0; i < y.length; i++) {
            int k = i - pre;
            y[i] = k < 0 ? x[n + k] : k < n ? x[k] : x[(k - n) % n];
        }
        Envelope.kWeight(y, rate);
        double[] c = new double[y.length + 1];
        for (int i = 0; i < y.length; i++) c[i + 1] = c[i] + y[i] * y[i];
        double best = 0;
        int end = loop ? n : Math.max(1, n - w);
        for (int i = 0; i < end; i += h) best = Math.max(best, (c[pre + Math.min(i + w, y.length - pre)] - c[pre + i]) / w);
        return -0.691 + 10 * Math.log10(best + 1e-15);
    }

    private static int variants(JsonObject json, String event) {
        return json.getAsJsonObject(event).getAsJsonArray("sounds").size();
    }

    private static InputStream open(String path) {
        InputStream in = SoundAssetsTest.class.getResourceAsStream(path);
        assertNotNull(in, path);
        return in;
    }

    /** Number of channels from the Vorbis header: “\1vorbis”, version (4 bytes), channels (1 bytes). */
    private static int vorbisChannels(byte[] head) {
        byte[] magic = "\u0001vorbis".getBytes(StandardCharsets.ISO_8859_1);
        outer:
        for (int i = 0; i + magic.length + 5 < head.length; i++) {
            for (int j = 0; j < magic.length; j++) if (head[i + j] != magic[j]) continue outer;
            return head[i + magic.length + 4];
        }
        return -1;
    }
}
