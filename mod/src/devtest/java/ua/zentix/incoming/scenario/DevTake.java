package ua.zentix.incoming.scenario;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.fx.layer.BallTimes;
import ua.zentix.incoming.client.nuclear.ClientNuclear;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * One try in the running dev client ({@link DevHands}, {@code fps} and {@code film}): sends a command, finds the second zero
 * (the flash of the detonation it brings, or the command itself) and counts frames by second from there, or writes a
 * frame at every exact 1/fps of the effect. Between tries the game idles at {@link #IDLE_FPS} so that the machine rests.
 */
class DevTake {
    static final int IDLE_FPS = 30;
    /** {@code Options.framerateLimit}'s "unlimited". */
    private static final int UNCAPPED = 260;
    /** Longest wait for the flash: a missile's flight is 90 s. */
    private static final double FLASH_S = 300;

    private final String command;
    private final boolean flash;
    private final double warm, seconds;
    private final Consumer<String> answer;
    private final Path out;
    /** Film: frames a second of the effect and the world's rate while they are taken; 0 for a measurement. */
    private final int filmFps;
    private final float filmRate;

    private final long armed = System.nanoTime();
    private long sent, zero;
    private @Nullable ClientNuclear.Active before;
    private long[] frames = new long[1 << 14];
    private int n;
    private int shown;
    /** Server ticks since the command (end, length, processor time), written by the server thread. */
    private final long[] tickEnd = new long[1 << 14], tickNanos = new long[1 << 14], tickCpu = new long[1 << 14], tickWait = new long[1 << 14];
    private @Nullable CoreWait serverWait;
    private volatile int ticks;
    private long tickStart, tickStartCpu, tickStartWait;
    private @Nullable String refused;

    /** {@code now|flash <seconds> <warm s> <command>}: {@code out} gets the raw frame times after the zero's epoch ms (or the film's frames). */
    DevTake(String from, double seconds, double warm, int filmFps, float filmRate, String command, Path out, Consumer<String> answer) {
        if (!from.equals("now") && !from.equals("flash")) throw new IllegalArgumentException("now or flash, not " + from);
        if (!(seconds > 0 && seconds <= 600) || command.isBlank()) throw new IllegalArgumentException("seconds 0-600 and a command");
        flash = from.equals("flash");
        this.seconds = seconds;
        this.warm = warm;
        this.filmFps = filmFps;
        this.filmRate = filmRate;
        this.command = command.startsWith("/") ? command.substring(1) : command;
        this.out = out;
        this.answer = answer;
        cap(UNCAPPED);
    }

    static void cap(int fps) {
        var options = Minecraft.getInstance().options;
        options.enableVsync().set(false);
        options.framerateLimit().set(fps);
    }

    /** The game refused the command: nothing will come. */
    void refuse(String why) {
        refused = why;
    }

    void serverTick(boolean start) {
        long now = System.nanoTime(), cpu = java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
        if (serverWait == null) serverWait = new CoreWait();
        long wait = serverWait.nanos();
        if (start) { tickStart = now; tickStartCpu = cpu; tickStartWait = wait; }
        else if (tickStart != 0 && ticks < tickEnd.length) {
            tickEnd[ticks] = now;
            tickNanos[ticks] = now - tickStart;
            tickCpu[ticks] = cpu - tickStartCpu;
            tickWait[ticks] = wait - tickStartWait;
            ticks++;
        }
    }

    /** Lengths of the server's ticks that ended between two moments ({@link System#nanoTime}), ms, the shortest first. */
    final double[] serverTicks(long from, long to) {
        int n = Math.min(ticks, tickEnd.length);
        return java.util.stream.IntStream.range(0, n).filter(i -> tickEnd[i] >= from && tickEnd[i] < to).mapToDouble(i -> tickNanos[i] / 1e6).sorted().toArray();
    }

    /** The same ticks as they came: begin, length, processor time, time without a core, ns. */
    final java.util.List<long[]> serverTickList(long from, long to) {
        int n = Math.min(ticks, tickEnd.length);
        return java.util.stream.IntStream.range(0, n).filter(i -> tickEnd[i] >= from && tickEnd[i] < to).mapToObj(i -> new long[]{tickEnd[i] - tickNanos[i], tickNanos[i], tickCpu[i], tickWait[i]}).toList();
    }

    /** After every rendered frame; true once the try is over (its answer is given). */
    boolean frame(Minecraft mc) {
        long now = System.nanoTime();
        if (refused != null && zero == 0 | !flash) return end("error " + command + ": " + refused);
        if (mc.player == null) return end("error the world is closed");
        if (sent == 0) {
            // the card and the processor leave their idle clocks before anything is counted
            if ((now - armed) / 1e9 < warm) return false;
            before = newest();
            sent = now;
            mc.player.connection.sendCommand(command);
            if (!flash) zero(mc, now, 0);
        } else if (zero == 0) {
            var a = newest();
            if (a != null && a != before) zero(mc, now, a.seconds(0));
            else if ((now - sent) / 1e9 > FLASH_S) return end("error no detonation within " + (int) FLASH_S + " s");
        }
        if (filmFps > 0) return film(mc, now);
        if (n == frames.length) frames = Arrays.copyOf(frames, n * 2);
        frames[n++] = now;
        if (zero == 0 || (now - zero) / 1e9 < seconds) return false;
        return end(report());
    }

    private void zero(Minecraft mc, long now, double age) {
        zero = now - (long) (age * 1e9);
        if (filmFps > 0) rate(mc, filmRate);
        else BallTimes.start(zero);
    }

    private static @Nullable ClientNuclear.Active newest() {
        var all = ClientNuclear.detonations();
        return all.isEmpty() ? null : all.getLast();
    }

    private static void rate(Minecraft mc, float rate) {
        var server = mc.getSingleplayerServer();
        if (server != null) server.execute(() -> server.tickRateManager().setTickRate(rate));
    }

    /** A slowed world: each frame of the film is the first render at or past its moment of the effect. */
    private boolean film(Minecraft mc, long now) {
        if (zero == 0) return false;
        var a = flash ? newest() : null;
        double age = a != null ? a.seconds(mc.getTimer().getGameTimeDeltaPartialTick(false)) : (now - zero) / 1e9 * filmRate / 20;
        if (age < shown / (double) filmFps) return false;
        var image = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        // a renderer slower than the film repeats its frame: the clip's seconds stay the effect's
        int first = shown, next = Math.max(first + 1, Math.min((int) (age * filmFps) + 1, (int) Math.ceil(seconds * filmFps)));
        shown = next;
        Util.ioPool().execute(() -> {
            try (image) {
                Files.createDirectories(out);
                image.writeToFile(file(first));
                for (int i = first + 1; i < next; i++) Files.copy(file(first), file(i));
            } catch (IOException e) {
                Incoming.LOG.warn("DEV film: {} not written", file(first), e);
            }
        });
        if (shown < seconds * filmFps) return false;
        rate(mc, 20);
        return end(String.format(Locale.ROOT, "ok %d frames of %.1f s", shown, seconds));
    }

    private Path file(int i) {
        return out.resolve(String.format(Locale.ROOT, "f%05d.png", i));
    }

    /** The try broke: its answer and the game's usual pace. */
    void fail(Throwable why) {
        end("error " + why);
    }

    boolean end(String result) {
        if (result.startsWith("error") && filmFps > 0) rate(Minecraft.getInstance(), 20);
        BallTimes.stop();
        if (serverWait != null) serverWait.close();
        cap(IDLE_FPS);
        answer.accept(result);
        return true;
    }

    private String report() {
        int secs = (int) Math.ceil(seconds);
        int[] fps = new int[secs];
        double[] worst = new double[secs], tick = new double[secs];
        int over50 = 0, over100 = 0;
        StringBuilder raw = new StringBuilder("zero " + (System.currentTimeMillis() - (System.nanoTime() - zero) / 1_000_000) + "\n");
        for (int i = 1; i < n; i++) {
            double at = (frames[i] - zero) / 1e9, ms = (frames[i] - frames[i - 1]) / 1e6;
            raw.append(String.format(Locale.ROOT, "%.4f %.2f%n", at, ms));
            if (at < 0 || at >= secs) continue;
            fps[(int) at]++;
            worst[(int) at] = Math.max(worst[(int) at], ms);
            if (ms > 50) over50++;
            if (ms > 100) over100++;
        }
        double[] lengths = new double[ticks];
        int m = 0;
        for (int i = 0; i < ticks; i++) {
            double at = (tickEnd[i] - zero) / 1e9;
            if (at < 0 || at >= secs) continue;
            lengths[m++] = tickNanos[i] / 1e6;
            tick[(int) at] = Math.max(tick[(int) at], tickNanos[i] / 1e6);
        }
        Arrays.sort(lengths, 0, m);
        try {
            Files.createDirectories(out.getParent());
            Files.writeString(out, raw);
        } catch (IOException e) {
            Incoming.LOG.warn("DEV fps: {} not written", out, e);
        }
        StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "ok %s; zero %.1f s after the command%n second  FPS  longest frame ms  longest tick ms%n", command, (zero - sent) / 1e9));
        for (int k = 0; k < secs; k++) s.append(String.format(Locale.ROOT, " %3d-%-3d %4d %11.0f %16.0f%n", k, k + 1, fps[k], worst[k], tick[k]));
        s.append(String.format(Locale.ROOT, "longest frame %.0f ms, over 50 ms %d, over 100 ms %d; server tick p95 %.0f ms, longest %.0f ms",
                Arrays.stream(worst).max().orElse(0), over50, over100, m == 0 ? 0 : lengths[(int) (m * 0.95)], m == 0 ? 0 : lengths[m - 1]));
        s.append('\n').append(BallTimes.stop());
        return s.toString();
    }
}
