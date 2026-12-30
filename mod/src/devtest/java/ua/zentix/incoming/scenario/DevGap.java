package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.fx.layer.BallTimes;
import ua.zentix.incoming.client.fx.layer.FrameChain;
import ua.zentix.incoming.client.nuclear.ClientNuclear;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** {@code gap}: one whole nuclear burst drawn in one way ({@link BallTimes.Way}), its frames cut into pieces without a gap ({@link FrameChain}), into a file that {@code tools/ball_gap.sh} lays beside those of the other bursts. */
final class DevGap extends DevTake {
    private final String command;
    private final double seconds;
    private final Path out;
    private final BallTimes.Way way;
    private final long armed = System.nanoTime();
    private final CardClock card = new CardClock();
    private final List<FrameChain.Frame> frames = new ArrayList<>();
    private final Consumer<RenderFrameEvent.Pre> pre = e -> FrameChain.begin();
    private final Consumer<RenderFrameEvent.Post> post = e -> FrameChain.end();
    private final Consumer<RenderLevelStageEvent> stage = e -> FrameChain.mark(e.getStage().toString().replace("minecraft:", ""));
    private @Nullable ClientNuclear.Active before;
    private long sent, zero;

    /** {@code <way> <seconds> <file> <command>}. */
    DevGap(BallTimes.Way way, double seconds, String command, Path out, Consumer<String> answer) {
        super("now", 1, 0, 0, 0, command, out, answer);
        this.way = way; this.seconds = seconds; this.command = command; this.out = out;
        // before the mod's own listeners, or its layer would be the world's
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, RenderFrameEvent.Pre.class, pre);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderFrameEvent.Post.class, post);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, RenderLevelStageEvent.class, stage);
        BallTimes.way = way;
    }

    private static @Nullable ClientNuclear.Active newest() { var all = ClientNuclear.detonations(); return all.isEmpty() ? null : all.getLast(); }

    @Override
    boolean frame(Minecraft mc) {
        long now = System.nanoTime();
        if (mc.player == null) return end("error the world is closed");
        if (sent == 0) {
            if ((now - armed) / 1e9 < 5) return false;
            before = newest(); sent = now;
            FrameChain.start(frames::add);
            mc.player.connection.sendCommand(command);
            return false;
        }
        if (zero == 0) {
            var a = newest();
            if ((now - sent) / 1e9 > 300) return end("error no detonation within 300 s");
            if (a == null || a == before) return false;
            zero = now - (long) (a.seconds(0) * 1e9);
            card.count();
        }
        // a few frames more: the card tells of the last ones later
        if ((now - zero) / 1e9 < seconds + .5) return false;
        return end(report());
    }

    private String report() {
        double[] c = card.stop();
        int n = (int) Math.ceil(seconds);
        int[] count = new int[n];
        double[] longest = new double[n];
        String[] why = new String[n];
        Map<String, long[]> sums = FrameChain.sums();
        long used = 0, behind = 0, swap = 0;
        for (int i = 0; i < frames.size(); i++) {
            FrameChain.Frame f = frames.get(i);
            double at = (f.at() - zero) / 1e9;
            if (at < 0 || at >= seconds) continue;
            used++; behind += f.behind(); FrameChain.sum(sums, f);
            long work = 0;
            for (long w : f.work()) work += w;
            double whole = i + 1 < frames.size() ? (frames.get(i + 1).at() - f.at()) / 1e6 : work / 1e6;
            swap += (long) (whole * 1e6) - work;
            int s = (int) at;
            count[s]++;
            if (whole <= longest[s]) continue;
            longest[s] = whole;
            int most = 0;
            for (int k = 1; k < f.work().length; k++) if (f.work()[k] > f.work()[most]) most = k;
            int far = 0;
            for (int k = 1; k < f.card().length; k++) if (f.card()[k] > f.card()[far]) far = k;
            why[s] = String.format(Locale.ROOT, "processor %s %.1f, card %s %.1f", f.names()[most], f.work()[most] / 1e6, f.names()[far], f.card()[far] / 1e6);
        }
        StringBuilder s = new StringBuilder();
        double k = 1e6 * Math.max(used, 1);
        s.append(String.format(Locale.ROOT, "way\t%s%nframes\t%d%nseconds\t%.1f%nmhz\t%.0f%nwatts\t%.1f%nbehind\t%.3f%nswap\t%.3f%n", way.name().toLowerCase(Locale.ROOT), used, seconds, c[2] == 0 ? 0 : c[0] / c[2], c[2] == 0 ? 0 : c[1] / c[2], behind / k, swap / k));
        sums.forEach((name, v) -> s.append(String.format(Locale.ROOT, "piece\t%s\t%.4f\t%.4f%n", name, v[0] / k, v[1] / k)));
        for (int i = 0; i < n; i++) s.append(String.format(Locale.ROOT, "second\t%d\t%d\t%.1f\t%s%n", i, count[i], longest[i], why[i]));
        try {
            Files.createDirectories(out.getParent());
            Files.writeString(out, s);
        } catch (IOException e) {
            return "error " + out + ": " + e;
        }
        return "ok " + out.getFileName() + ", " + used + " frames";
    }

    @Override
    boolean end(String result) {
        FrameChain.stop(); card.close();
        BallTimes.way = BallTimes.Way.SHIPPED;
        NeoForge.EVENT_BUS.unregister(pre); NeoForge.EVENT_BUS.unregister(post); NeoForge.EVENT_BUS.unregister(stage);
        return super.end(result);
    }
}
