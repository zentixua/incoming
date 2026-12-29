package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.fx.layer.BallTimes;
import ua.zentix.incoming.client.nuclear.ClientNuclear;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;

/** {@code variants}: the light of a nuclear ball held at one moment ({@code /tick freeze}) and drawn in several ways in turn ({@link BallTimes.Way}), what each costs in one table: what no pass's timer shows is found by leaving parts out. */
final class DevVariants extends DevTake {
    private static final BallTimes.Way[] WAYS = {BallTimes.Way.AT_ONCE, BallTimes.Way.NO_RAYS, BallTimes.Way.ONE_STEP, BallTimes.Way.NO_MEAN, BallTimes.Way.BODIES_KEPT, BallTimes.Way.NO_FILTER,
            BallTimes.Way.NO_READING, BallTimes.Way.OFF, BallTimes.Way.SHIPPED, BallTimes.Way.AT_ONCE, BallTimes.Way.SHIPPED, BallTimes.Way.OFF};
    /** Of a burst that goes on: these in turn, {@link #TURN} s each, over and over; the first {@link #SKIP} s of a turn are not counted. */
    private static final BallTimes.Way[] LIVE = {BallTimes.Way.OFF, BallTimes.Way.AT_ONCE, BallTimes.Way.SHIPPED, BallTimes.Way.NO_READING};
    private static final double TURN = .3, SKIP = .1;
    /** Between two ways, s: the last one's frames leave the card, and its clock settles. */
    private static final double SETTLE = 1.5;

    private final String command;
    private final double age, each;
    private final boolean live;
    /** By way: frames, seconds, and the sums of all that is counted. */
    private final double[][] sums = new double[LIVE.length][2 + 14];
    private final long armed = System.nanoTime();
    private final Consumer<RenderFrameEvent.Pre> pre = e -> begins();
    private final Consumer<RenderFrameEvent.Post> post = e -> ends();
    private final StringBuilder table = new StringBuilder();
    private @Nullable ClientNuclear.Active before;
    private @Nullable Process smi;
    private long sent, since, zero;
    private int k = -1;
    private boolean counts;
    private int frames;
    private long drew, waited, began, ended;
    /** What the driver says of the card: sums of its clock, MHz, and power, W, and how many. */
    private double clock, power;
    private int said;

    /** {@code <age s> <seconds a way> <command>}: held at that age; {@code live}: not held, from that age on for so many seconds in all. */
    DevVariants(boolean live, double age, double each, String command, Path out, Consumer<String> answer) {
        super("now", 1, 0, 0, 0, command, out, answer);
        this.live = live; this.age = age; this.each = each; this.command = command.startsWith("/") ? command.substring(1) : command;
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, pre);
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, post);
        try {
            smi = new ProcessBuilder("nvidia-smi", "--query-gpu=clocks.gr,power.draw", "--format=csv,noheader,nounits", "-lms", "200").redirectErrorStream(true).start();
            Process p = smi;
            Thread t = new Thread(() -> read(p), "dev-smi");
            t.setDaemon(true); t.start();
        } catch (IOException none) {
            smi = null;
        }
    }

    private void read(Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] a = line.split(",");
                try {
                    double mhz = Double.parseDouble(a[0].trim()), w = Double.parseDouble(a[1].trim());
                    synchronized (this) { if (counts) { clock += mhz; power += w; said++; } }
                } catch (NumberFormatException | ArrayIndexOutOfBoundsException other) {
                    // a card that does not tell
                }
            }
        } catch (IOException over) {
            // stopped
        }
    }

    private void begins() {
        began = System.nanoTime();
        if (counts && ended != 0) waited += began - ended;
        BallTimes.whole(true);
    }

    private void ends() {
        BallTimes.whole(false);
        ended = System.nanoTime();
        if (counts && began != 0) { drew += ended - began; frames++; }
    }

    private static @Nullable ClientNuclear.Active newest() { var all = ClientNuclear.detonations(); return all.isEmpty() ? null : all.getLast(); }

    @Override
    boolean frame(Minecraft mc) {
        long now = System.nanoTime();
        if (mc.player == null) return end("error the world is closed");
        if (sent == 0) {
            if ((now - armed) / 1e9 < 5) return false;
            before = newest(); sent = now;
            mc.player.connection.sendCommand(command);
            return false;
        }
        var a = newest();
        if (k < 0) {
            if ((now - sent) / 1e9 > 300) return end("error no detonation within 300 s");
            if (a == null || a == before || a.seconds(0) < age) return false;
            if (!live) mc.player.connection.sendCommand("tick freeze");
            BallTimes.start(now);
            table.append(String.format(Locale.ROOT, "ok %s; " + (live ? "going on" : "held") + " from %.1f s after the flash, %.1f s " + (live ? "in all" : "a way") + "%n %-12s %6s %7s %7s %7s | %5s %5s %6s %9s %5s | %5s %6s %6s %5s | %5s %5s %5s%n", command, a.seconds(0), each, "way", "FPS", "card",
                    "draws", "waits", "ball", "rays", "filter", "composite", "hand", "land", "blocks", "bodies", "calls", "MHz", "W", "age"));
            zero = now;
            next(now);
            return false;
        }
        double t = (now - since) / 1e9;
        if (!counts) {
            if (t < (live ? SKIP : SETTLE)) return false;
            BallTimes.clear();
            synchronized (this) { clock = power = 0; said = 0; counts = true; }
            frames = 0; drew = waited = began = ended = 0; since = now;
            return false;
        }
        if (t < (live ? TURN - SKIP : each)) return false;
        double[] m = BallTimes.means();
        if (live) return turn(now, t, m, a);
        // the same moment in each way, for the eye
        picture(mc, k + "_" + WAYS[k].name().toLowerCase(Locale.ROOT));
        synchronized (this) {
            counts = false;
            table.append(String.format(Locale.ROOT, " %-12s %6.1f %7.2f %7.2f %7.2f | %5.2f %5.2f %6.2f %9.2f %5.2f | %5.2f %6.2f %6.2f %5.2f | %5.0f %5.1f %5.2f%n", WAYS[k].name().toLowerCase(Locale.ROOT), frames / t, m[0],
                    drew / 1e6 / Math.max(frames, 1), waited / 1e6 / Math.max(frames, 1), m[1], m[2], m[3], m[4], m[5], m[6], m[7], m[8], m[9], said == 0 ? 0 : clock / said, said == 0 ? 0 : power / said, a == null ? 0 : a.seconds(0)));
        }
        if (k + 1 < WAYS.length) { next(now); return false; }
        return end(table + "card: the whole frame on it, first call to last; draws, waits: the processor in the frame's drawing and between two frames; all ms a frame. at_once is the light with all its rays every frame, each way below it leaves one thing out of that; shipped asks one ray a texel in turn");
    }

    private void picture(Minecraft mc, String name) {
        var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget());
        Path to = mc.gameDirectory.toPath().resolve("shots/way_" + name + ".png");
        net.minecraft.Util.ioPool().execute(() -> {
            try (image) { java.nio.file.Files.createDirectories(to.getParent()); image.writeToFile(to); } catch (IOException e) { ua.zentix.incoming.Incoming.LOG.warn("DEV variants: {} not written", to, e); }
        });
    }

    /** A turn of a burst that goes on is over. */
    private boolean turn(long now, double t, double[] m, @Nullable ClientNuclear.Active a) {
        double[] s = sums[k % LIVE.length];
        synchronized (this) {
            counts = false;
            s[0] += frames; s[1] += t;
            for (int i = 0; i < m.length; i++) s[2 + i] += m[i] * frames;
            s[12] += drew / 1e6; s[13] += waited / 1e6; s[14] += clock; s[15] += said;
        }
        // whole rounds: each way has the same moments of the burst
        if ((now - zero) / 1e9 < each || (k + 1) % LIVE.length != 0) { next(now); return false; }
        for (int i = 0; i < LIVE.length; i++) {
            double[] w = sums[i];
            double n = Math.max(w[0], 1);
            table.append(String.format(Locale.ROOT, " %-12s %6.1f %7.2f %7.2f %7.2f | %5.2f %5.2f %6.2f %9.2f %5.2f | %5.2f %6.2f %6.2f %5.2f | %5.0f %5s %5.2f%n", LIVE[i].name().toLowerCase(Locale.ROOT), w[0] / w[1], w[2] / n, w[12] / n, w[13] / n, w[3] / n,
                    w[4] / n, w[5] / n, w[6] / n, w[7] / n, w[8] / n, w[9] / n, w[10] / n, w[11] / n, w[15] == 0 ? 0 : w[14] / w[15], "", a == null ? 0 : a.seconds(0)));
        }
        return end(table + "each way had " + (k + 1) / LIVE.length + " turns of " + (TURN - SKIP) + " s, one after another");
    }

    private void next(long now) { k++; since = now; BallTimes.way = live ? LIVE[k % LIVE.length] : WAYS[k]; }

    @Override
    boolean end(String result) {
        BallTimes.way = BallTimes.Way.SHIPPED;
        NeoForge.EVENT_BUS.unregister(pre); NeoForge.EVENT_BUS.unregister(post);
        if (smi != null) smi.destroy();
        var player = Minecraft.getInstance().player;
        if (k >= 0 && !live && player != null) player.connection.sendCommand("tick unfreeze");
        return super.end(result);
    }
}
