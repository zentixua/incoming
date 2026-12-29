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
            BallTimes.Way.NO_READING, BallTimes.Way.OFF, BallTimes.Way.SHIPPED, BallTimes.Way.AT_ONCE, BallTimes.Way.OFF};
    /** Between two ways, s: the last one's frames leave the card, and its clock settles. */
    private static final double SETTLE = 1.5;

    private final String command;
    private final double age, each;
    private final long armed = System.nanoTime();
    private final Consumer<RenderFrameEvent.Pre> pre = e -> begins();
    private final Consumer<RenderFrameEvent.Post> post = e -> ends();
    private final StringBuilder table = new StringBuilder();
    private @Nullable ClientNuclear.Active before;
    private @Nullable Process smi;
    private long sent, since;
    private int k = -1;
    private boolean counts;
    private int frames;
    private long drew, waited, began, ended;
    /** What the driver says of the card: sums of its clock, MHz, and power, W, and how many. */
    private double clock, power;
    private int said;

    /** {@code <age s> <seconds a way> <command>}. */
    DevVariants(double age, double each, String command, Path out, Consumer<String> answer) {
        super("now", 1, 0, 0, 0, command, out, answer);
        this.age = age; this.each = each; this.command = command.startsWith("/") ? command.substring(1) : command;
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
            mc.player.connection.sendCommand("tick freeze");
            BallTimes.start(now);
            table.append(String.format(Locale.ROOT, "ok %s; held from %.1f s after the flash, %.1f s a way%n %-12s %6s %7s %7s %7s | %5s %5s %6s %9s %5s | %5s %6s %6s %5s | %5s %5s %5s%n", command, a.seconds(0), each, "way", "FPS", "card",
                    "draws", "waits", "ball", "rays", "filter", "composite", "hand", "land", "blocks", "bodies", "calls", "MHz", "W", "age"));
            next(now);
            return false;
        }
        double t = (now - since) / 1e9;
        if (!counts) {
            if (t < SETTLE) return false;
            BallTimes.clear();
            synchronized (this) { clock = power = 0; said = 0; counts = true; }
            frames = 0; drew = waited = began = ended = 0; since = now;
            return false;
        }
        if (t < each) return false;
        double[] m = BallTimes.means();
        synchronized (this) {
            counts = false;
            table.append(String.format(Locale.ROOT, " %-12s %6.1f %7.2f %7.2f %7.2f | %5.2f %5.2f %6.2f %9.2f %5.2f | %5.2f %6.2f %6.2f %5.2f | %5.0f %5.1f %5.2f%n", WAYS[k].name().toLowerCase(Locale.ROOT), frames / t, m[0],
                    drew / 1e6 / Math.max(frames, 1), waited / 1e6 / Math.max(frames, 1), m[1], m[2], m[3], m[4], m[5], m[6], m[7], m[8], m[9], said == 0 ? 0 : clock / said, said == 0 ? 0 : power / said, a == null ? 0 : a.seconds(0)));
        }
        if (k + 1 < WAYS.length) { next(now); return false; }
        return end(table + "card: the whole frame on it, first call to last; draws, waits: the processor in the frame's drawing and between two frames; all ms a frame. at_once is the light as it was measured before the two passes, each way below it leaves one thing out of that; shipped has two passes");
    }

    private void next(long now) { k++; since = now; BallTimes.way = WAYS[k]; }

    @Override
    boolean end(String result) {
        BallTimes.way = BallTimes.Way.SHIPPED;
        NeoForge.EVENT_BUS.unregister(pre); NeoForge.EVENT_BUS.unregister(post);
        if (smi != null) smi.destroy();
        var player = Minecraft.getInstance().player;
        if (k >= 0 && player != null) player.connection.sendCommand("tick unfreeze");
        return super.end(result);
    }
}
