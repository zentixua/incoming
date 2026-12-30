package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.fx.particle.FxBudget;
import ua.zentix.incoming.client.fx.particle.FxPool;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.FlashbackReplay;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * A Flashback video shows from its first frame what the replay shows at that tick (#823; {@code export} scenario, in a launcher's folder with Connector as {@code far-land}). A nuclear strike
 * is recorded, with the camera under its falling ash. The replay is then played up to a tick, put there by a jump, and exported from there by another eye: the show's age, the time of day and the ash in the
 * air must agree. {@code -Dincoming.export.after=1700}: ticks from the burst to the end of the recording. Lines {@code SCENARIO export}, at the end {@code SCENARIO export ok|FAIL}.
 */
final class ExportCheck {
    private static final int AFTER = Integer.getInteger("incoming.export.after", 1700), AWAY = 700, PLAYED = 400, PATIENCE = 12_000;

    /** What there is at a moment: replay tick, the show's age in ticks, time of day, flakes round the eye. */
    private record Seen(double tick, double age, long day, int ash) {
        static Seen now() {
            var all = ClientNuclear.detonations();
            return new Seen(Replay.position(), all.isEmpty() ? -1 : all.getFirst().ticks(0), Minecraft.getInstance().level.getDayTime(), around(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()));
        }

        private static int around(Vec3 eye) {
            return FxPool.INSTANCE.near(FxBudget.ASH, eye.x, eye.y, eye.z, 30);
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "tick %.2f, age %.1f, day time %d, ash %d", tick, age, day, ash);
        }
    }

    private final Deque<BooleanSupplier> steps = new ArrayDeque<>();
    private final List<String> fails = new ArrayList<>();
    private int inStep, at;
    private long started;
    private Vec3 eye;
    private Path saved;
    private Seen played, jumped, wentOn, there, exported;

    ExportCheck() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::tick);
        // an export draws without the frame events; the first frame's flakes are there by now
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor e) -> {
            if (exported == null && FlashbackReplay.exporting() && e.getCamera().getPosition().distanceTo(eye) > 40) exported = Seen.now();
        });
        Minecraft mc = Minecraft.getInstance();
        steps.add(() -> mc.level != null && mc.player != null && inStep > 60);
        run(() -> {
            command("gamemode spectator");
            command("gamerule doDaylightCycle true");
            command("time set noon");
        });
        steps.add(() -> inStep > 60);
        run(() -> {
            int x = mc.player.getBlockX(), z = mc.player.getBlockZ();
            eye = new Vec3(x + .5, mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 12, z + .5);
            command(String.format(Locale.ROOT, "tp @s %s %s %s -90 5", eye.x, eye.y, eye.z));
            FarLandCheck.call("com.moulberry.flashback.Flashback", "startRecordingReplay");
        });
        steps.add(() -> inStep > 100);
        run(() -> {
            command(String.format(Locale.ROOT, "incoming nuke now at %d 80 %d 15 ground", (int) eye.x + AWAY, (int) eye.z));
            // without a card its smoke takes seconds a frame, and nothing here is judged by eye
            mc.noRender = true;
        });
        steps.add(() -> inStep >= AFTER);
        run(() -> {
            Incoming.LOG.info("SCENARIO export live: {}", Seen.now());
            at = FarLandCheck.written() - 40;
            started = System.currentTimeMillis();
            FarLandCheck.save();
            leave();
        });
        steps.add(() -> mc.level == null && inStep >= 100 && (saved = FarLandCheck.replay(started)) != null);
        run(() -> mc.tell(() -> {
            try {
                Class.forName("com.moulberry.flashback.Flashback").getMethod("openReplayWorld", Path.class).invoke(null, saved);
            } catch (ReflectiveOperationException e) {
                fails.add("replay not opened: " + e);
                steps.clear();
            }
        }));
        steps.add(() -> mc.level != null && mc.player != null && Replay.active() && inStep > 100);
        run(() -> {
            FarLandCheck.seek(at - PLAYED);
            mc.player.moveTo(eye.x, eye.y, eye.z, -90, 5);
        });
        steps.add(() -> inStep > 100);
        run(() -> pause(false));
        steps.add(() -> Replay.position() >= at);
        run(() -> {
            pause(true);
            played = Seen.now();
            Incoming.LOG.info("SCENARIO export played: {}", played);
            if (played.ash < 200) fails.add("no ash to compare: " + played.ash);
        });
        run(() -> FarLandCheck.seek(at - PLAYED));
        steps.add(() -> inStep > 60);
        run(() -> FarLandCheck.seek(at));
        steps.add(() -> inStep > 60);
        run(() -> {
            jumped = Seen.now();
            Incoming.LOG.info("SCENARIO export jumped: {}", jumped);
            pause(false);
        });
        steps.add(() -> Replay.position() > jumped.tick + 5);
        run(() -> {
            pause(true);
            wentOn = Seen.now();
            Incoming.LOG.info("SCENARIO export went on: {}", wentOn);
            FarLandCheck.seek(at - PLAYED);
        });
        steps.add(() -> inStep > 60);
        run(() -> {
            FarLandCheck.seek(at);
            mc.player.moveTo(eye.x, eye.y + 8, eye.z + 60, -90, 5);
        });
        steps.add(() -> inStep > 60);
        run(() -> {
            // how much ash is round an eye depends on the ground under it: the video's own place in the replay is what it is held against
            there = Seen.now();
            Incoming.LOG.info("SCENARIO export from the video's place: {}", there);
            mc.player.moveTo(eye.x, eye.y, eye.z, -90, 5);
            // the video begins while the replay stands elsewhere: at its own tick Flashback prepares nothing
            FarLandCheck.seek(at - PLAYED);
        });
        steps.add(() -> inStep > 60);
        run(() -> FarLandCheck.export("export", eye.add(0, 8, 60), -90, 5, at, 20));
        steps.add(() -> exported != null);
        run(() -> {
            Incoming.LOG.info("SCENARIO export exported: {}", exported);
            // the clocks against the jump to the same tick: a slow machine plays past it
            if (Math.abs(exported.age - jumped.age) > 1) fails.add("the show's age");
            if (Math.abs(exported.day - jumped.day) > 20) fails.add("the time of day");
            alike(jumped, played);
            alike(wentOn, played);
            alike(exported, there);
        });
    }

    private void alike(Seen is, Seen as) {
        if (is.ash < as.ash * .6 || is.ash > as.ash * 1.6) fails.add("ash " + is.ash + " for " + as.ash);
    }

    private void run(Runnable what) {
        steps.add(() -> {
            what.run();
            return true;
        });
    }

    private static void command(String text) {
        Minecraft.getInstance().player.connection.sendCommand(text);
    }

    private static void pause(boolean on) {
        Object server = FarLandCheck.call("com.moulberry.flashback.Flashback", "getReplayServer");
        try {
            server.getClass().getField("replayPaused").setBoolean(server, on);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void leave() {
        Minecraft mc = Minecraft.getInstance();
        mc.tell(() -> {
            mc.level.disconnect();
            mc.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
            mc.setScreen(new TitleScreen());
        });
    }

    private void tick(ClientTickEvent.Post e) {
        if (FlashbackReplay.exporting()) {
            return;
        }
        if (steps.isEmpty()) return;
        inStep++;
        try {
            while (!steps.isEmpty() && steps.peek().getAsBoolean()) {
                steps.poll();
                inStep = 0;
            }
            if (inStep > PATIENCE) {
                fails.add("a step took too long, " + steps.size() + " left");
                steps.clear();
            }
        } catch (RuntimeException | LinkageError x) {
            Incoming.LOG.error("SCENARIO export", x);
            fails.add(x.toString());
            steps.clear();
        }
        if (!steps.isEmpty()) return;
        Incoming.LOG.info("SCENARIO export {}", fails.isEmpty() ? "ok" : "FAIL " + String.join("; ", fails));
        Incoming.LOG.info("SCENARIO done");
        Minecraft.getInstance().stop();
    }
}
