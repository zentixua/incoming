package ua.zentix.incoming.scenario;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;
import ua.zentix.incoming.Atmosphere;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.nuclear.EyeShields;
import ua.zentix.incoming.client.nuclear.NukeMoment;
import ua.zentix.incoming.client.nuclear.moment.SceneClock;
import ua.zentix.incoming.client.nuclear.moment.Weights;
import ua.zentix.incoming.client.screen.IncomingConfigScreen;
import ua.zentix.incoming.client.screen.SettingsScreen;
import ua.zentix.incoming.nuclear.model.MushroomModel;

/** The sandbox's word {@code moment}: the scene of a flash as a table, one line a frame. */
final class MomentTrace {
    private static final Path OUT = Path.of("fx", "out", "moment.csv"), LAW = Path.of("fx", "out", "moment-law.csv"), HEARD = Path.of("fx", "out", "moment-sounds.txt"), JOLT = Path.of("fx", "out", "moment-jolt.csv"), WAV = Path.of("audio.wav");
    private static boolean on;
    private static String last = "";

    private MomentTrace() {}

    static void run(List<String> args) {
        Minecraft mc = Minecraft.getInstance();
        var mod = ModList.get().getModContainerById(Incoming.MOD_ID).orElseThrow();
        switch (args.getFirst()) {
            case "off" -> on = false;
            // the world as players have it: the sandbox starts with the real wave (TestScale)
            case "world" -> IncomingConfig.SERVER.speed.choose(IncomingConfig.ScalePreset.GAME, MomentTrace::put);
            case "settings" -> mc.setScreen(new SettingsScreen(mod, null));
            // the game's own music, which a flash breaks off
            case "music" -> {
                mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MUSIC).set(1.0);
                mc.getSoundManager().stop(null, net.minecraft.sounds.SoundSource.MUSIC);
                mc.getMusicManager().startPlaying(net.minecraft.sounds.Musics.GAME);
            }
            case "page" -> SettingsScreen.flash(mod);
            case "all" -> mc.setScreen(new IncomingConfigScreen(mod, null));
            // one recording for every flash: 1, 7, 13, 19 the main arm, 0, 6 the other, -1 any (EyeShields.answer)
            case "take" -> EyeShields.pinned = Integer.parseInt(args.get(1));
            case "law" -> write(LAW, law(Double.parseDouble(args.get(1)), Double.parseDouble(args.get(2))), false);
            default -> {
                IncomingConfig.CLIENT.style.choose(Atmosphere.valueOf(args.getFirst().toUpperCase(Locale.ROOT)), MomentTrace::put);
                on = true;
                write(OUT, NukeMoment.COLUMNS + ",arm,ring,strike\n", false);
                write(HEARD, "", false);
                write(JOLT, "age,met,audio_bytes,pitch,yaw,roll\n", false);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void put(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<?> v, Object to) { ((net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<Object>) v).set(to); }

    static void drawn() {
        if (!on) return;
        String line = NukeMoment.describe();
        if (line.isEmpty() || line.equals(last)) return;
        last = line;
        write(OUT, line + String.format(Locale.ROOT, ",%.3f,%.3f,%.3f\n", EyeShields.up(), volume("nuke.tinnitus"), volume("nuke.strike")), true);
        heard(line.substring(0, line.indexOf(',')));
        jolt(line.split(","));
    }

    /** Where the camera leans in this frame, and how much of the sound has been written by then: the wave's blow and its jolt must meet within a tick. */
    private static void jolt(String[] line) {
        Minecraft mc = Minecraft.getInstance();
        var c = mc.gameRenderer.getMainCamera();
        long bytes = mc.gameDirectory.toPath().resolve(WAV).toFile().length();
        write(JOLT, String.format(Locale.ROOT, "%s,%s,%d,%.4f,%.4f,%.4f\n", line[0], line[2], bytes, c.getXRot(), c.getYRot(), c.getRoll()), true);
    }

    /** What holds a channel in this frame, with its volume: whose is a sound nobody expects. */
    private static void heard(String age) {
        StringBuilder out = new StringBuilder(age);
        for (var s : Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.keySet()) if (s.getVolume() > .005f) out.append(String.format(Locale.ROOT, " %s=%.2f", s.getLocation(), s.getVolume()));
        write(HEARD, out.append('\n').toString(), true);
    }

    /** How loud the event sounds now by the channels it holds; 0: it does not. */
    private static float volume(String event) {
        float most = 0;
        for (var s : Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.keySet()) if (s.getLocation().getPath().equals(event)) most = Math.max(most, s.getVolume());
        return most;
    }

    /** The clock alone, ten lines a second: a single flash in full view under the present preset. */
    private static String law(double kt, double wave) {
        IncomingConfig.Client c = IncomingConfig.CLIENT;
        var with = new SceneClock.Devices(c.flashEyes.get(), c.flashHand.get(), c.flashDeafness.get(), c.mushroomRoar.get());
        StringBuilder out = new StringBuilder("age,power,eyes_shut,arm_up,cut_off,roar,hush,reveal\n");
        for (int i = 0; i <= Math.ceil(wave * 10); i++) {
            Weights w = SceneClock.at(List.of(new SceneClock.Flash(i / 10.0, wave, MushroomModel.rollUpSeconds(kt, true), 1)), with);
            out.append(String.format(Locale.ROOT, "%.1f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f\n", i / 10.0, w.power(), w.eyesShut(), w.armUp(), w.cutOff(), w.roar(), w.hush(), w.reveal()));
        }
        return out.toString();
    }

    private static void write(Path to, String text, boolean append) {
        try {
            Path file = Minecraft.getInstance().gameDirectory.toPath().resolve(to);
            Files.createDirectories(file.getParent());
            if (append) Files.writeString(file, text, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            else Files.writeString(file, text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
