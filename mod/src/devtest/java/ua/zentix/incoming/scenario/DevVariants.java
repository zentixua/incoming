package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.fx.layer.BallTimes;
import ua.zentix.incoming.client.nuclear.ClientNuclear;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;

/** {@code variants}: the light of a nuclear ball held at one moment ({@code /tick freeze}) and drawn in several ways in turn ({@link BallTimes.Way}), what each costs in one table: what no pass's timer shows is found by leaving parts out. */
final class DevVariants extends DevTake {
    private static final BallTimes.Way[] WAYS = {BallTimes.Way.AT_ONCE, BallTimes.Way.NO_RAYS, BallTimes.Way.ONE_STEP, BallTimes.Way.NO_MEAN, BallTimes.Way.BODIES_KEPT, BallTimes.Way.NO_FILTER,
            BallTimes.Way.NO_READING, BallTimes.Way.EVERY_PIXEL, BallTimes.Way.NO_METER, BallTimes.Way.EACH, BallTimes.Way.RESTED, BallTimes.Way.CARRIED, BallTimes.Way.OFF, BallTimes.Way.SHIPPED, BallTimes.Way.AT_ONCE, BallTimes.Way.SHIPPED, BallTimes.Way.OFF};
    /** Of a burst that goes on: these in turn, {@link #TURN} s each, over and over; the first {@link #SKIP} s of a turn are not counted. */
    private static final BallTimes.Way[] LIVE = {BallTimes.Way.OFF, BallTimes.Way.AT_ONCE, BallTimes.Way.SHIPPED, BallTimes.Way.EVERY_PIXEL, BallTimes.Way.NO_METER, BallTimes.Way.NO_READING};
    private static final double TURN = .3, SKIP = .1;
    /** Between two ways, s: the last one's frames leave the card, and its clock settles. */
    private static final double SETTLE = 1.5;

    private final String command;
    private final double age, each;
    private final boolean live;
    /** By way: frames, seconds, and the sums of all that is counted. */
    private final double[][] sums = new double[LIVE.length][6 + BallTimes.names().length];
    private final double[] whole = new double[LIVE.length];
    private final long armed = System.nanoTime();
    private final Consumer<RenderFrameEvent.Pre> pre = e -> begins();
    private final Consumer<RenderFrameEvent.Post> post = e -> ends();
    private final StringBuilder table = new StringBuilder();
    private @Nullable ClientNuclear.Active before;
    private final CardClock card = new CardClock();
    private long sent, since, zero;
    private int k = -1;
    private boolean counts;
    private int frames;
    private long drew, waited, began, ended;

    /** {@code <age s> <seconds a way> <command>}: held at that age; {@code live}: not held, from that age on for so many seconds in all. */
    DevVariants(boolean live, double age, double each, String command, Path out, Consumer<String> answer) {
        super("now", 1, 0, 0, 0, command, out, answer);
        this.live = live; this.age = age; this.each = each; this.command = command.startsWith("/") ? command.substring(1) : command;
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, pre);
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, post);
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
            table.append(String.format(Locale.ROOT, "ok %s; " + (live ? "going on" : "held") + " from %.1f s after the flash, %.1f s " + (live ? "in all" : "a way") + "%n %-12s %6s %7s %7s %7s |", command, a.seconds(0), each, "way", "FPS",
                    "card", "draws", "waits"));
            for (String name : BallTimes.names()) table.append(String.format(Locale.ROOT, " %9s", name));
            table.append(String.format(Locale.ROOT, " | %5s %5s %5s%n", "MHz", "W", "age"));
            zero = now;
            next(now);
            return false;
        }
        double t = (now - since) / 1e9;
        if (!counts) {
            if (t < (live ? SKIP : SETTLE)) return false;
            BallTimes.clear();
            card.count(); counts = true;
            frames = 0; drew = waited = began = ended = 0; since = now;
            return false;
        }
        if (t < (live ? TURN - SKIP : each)) return false;
        double[] m = BallTimes.means(), c = card.stop();
        counts = false;
        if (live) return turn(now, t, m, c, a);
        // the same moment in each way, for the eye
        picture(mc, k + "_" + WAYS[k].name().toLowerCase(Locale.ROOT));
        row(WAYS[k], frames / t, m, drew / 1e6 / Math.max(frames, 1), waited / 1e6 / Math.max(frames, 1), c[2] == 0 ? 0 : c[0] / c[2], c[2] == 0 ? 0 : c[1] / c[2], a);
        if (k + 1 < WAYS.length) { next(now); return false; }
        return end(table + "card: the whole frame on it, first call to last; draws, waits: the processor in the frame's drawing and between two frames; all ms a frame. at_once is the light with all its rays every frame, each way below it leaves one thing out of that; shipped asks one ray a texel in turn; every_pixel is shipped without the light's half resolution, no_meter without the light meter");
    }

    private void picture(Minecraft mc, String name) {
        var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget());
        Path to = mc.gameDirectory.toPath().resolve("shots/way_" + name + ".png");
        net.minecraft.Util.ioPool().execute(() -> {
            try (image) { java.nio.file.Files.createDirectories(to.getParent()); image.writeToFile(to); } catch (IOException e) { ua.zentix.incoming.Incoming.LOG.warn("DEV variants: {} not written", to, e); }
        });
    }

    /** A turn of a burst that goes on is over. */
    private boolean turn(long now, double t, double[] m, double[] c, @Nullable ClientNuclear.Active a) {
        double[] s = sums[k % LIVE.length];
        s[0] += frames; s[1] += t; s[2] += drew / 1e6; s[3] += waited / 1e6; s[4] += c[0]; s[5] += c[2];
        for (int i = 1; i < m.length; i++) s[5 + i] += m[i] * frames;
        whole[k % LIVE.length] += m[0] * frames;
        // whole rounds: each way has the same moments of the burst
        if ((now - zero) / 1e9 < each || (k + 1) % LIVE.length != 0) { next(now); return false; }
        for (int i = 0; i < LIVE.length; i++) {
            double[] w = sums[i], mean = new double[1 + BallTimes.names().length];
            double n = Math.max(w[0], 1);
            mean[0] = whole[i] / n;
            for (int j = 1; j < mean.length; j++) mean[j] = w[5 + j] / n;
            row(LIVE[i], w[0] / w[1], mean, w[2] / n, w[3] / n, w[5] == 0 ? 0 : w[4] / w[5], 0, a);
        }
        return end(table + "each way had " + (k + 1) / LIVE.length + " turns of " + (TURN - SKIP) + " s, one after another");
    }

    /** {@code m}: the whole frame on the card, then the parts of {@link BallTimes#names}. */
    private void row(BallTimes.Way way, double fps, double[] m, double draws, double waits, double mhz, double watts, @Nullable ClientNuclear.Active a) {
        table.append(String.format(Locale.ROOT, " %-12s %6.1f %7.2f %7.2f %7.2f |", way.name().toLowerCase(Locale.ROOT), fps, m[0], draws, waits));
        for (int i = 1; i < m.length; i++) table.append(String.format(Locale.ROOT, " %9.2f", m[i]));
        table.append(String.format(Locale.ROOT, " | %5.0f %5.1f %5.2f%n", mhz, watts, a == null ? 0 : a.seconds(0)));
    }

    private void next(long now) { k++; since = now; BallTimes.way = live ? LIVE[k % LIVE.length] : WAYS[k]; }

    @Override
    boolean end(String result) {
        BallTimes.way = BallTimes.Way.SHIPPED;
        NeoForge.EVENT_BUS.unregister(pre); NeoForge.EVENT_BUS.unregister(post);
        card.close();
        var player = Minecraft.getInstance().player;
        if (k >= 0 && !live && player != null) player.connection.sendCommand("tick unfreeze");
        return super.end(result);
    }
}
