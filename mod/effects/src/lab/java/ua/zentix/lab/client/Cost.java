package ua.zentix.lab.client;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.lab.LabScene;

/**
 * Plays {@link LabScene}s one after another by the real clock, each at a place of its own, and writes what happened when: {@code -Dzentix.lab.cost=blast,house}
 * ({@code tools/parts_cost.sh}). Frames are measured beside it by the bench's observer (tools/stand); ticks of the server here. Lines of {@code cost/log.csv}:
 * what, scene number, scene, {@link System#nanoTime}, ms.
 */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class Cost {
    /** Before a scene, s: how the empty place runs. */
    private static final int REST = 5, APART = 3000;
    /** Pictures, s from the start; the frames around them do not count. */
    private static final double[] SHOTS = {1, 6, 18, 35};

    private final String[] scenes = System.getProperty("zentix.lab.cost", "").split(",");
    private PrintWriter out;
    private int at = -1, taken;
    private LabScene scene;
    private volatile boolean built;
    private boolean opened;
    private int ticks;
    private long ready, began, tick;

    public Cost() {
        if (scenes[0].isBlank()) return;
        for (String s : scenes) if (!LabScene.ALL.containsKey(s)) throw new IllegalArgumentException("no lab scene " + s + "; there are " + LabScene.ALL.keySet());
        new File("cost").mkdirs();
        try {
            out = new PrintWriter("cost/log.csv");
        } catch (IOException x) {
            throw new UncheckedIOException(x);
        }
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> {
            if (opened || !(e.getScreen() instanceof TitleScreen)) return;
            opened = true;
            Stage.flat(e.getScreen());
        });
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> tick = System.nanoTime());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> say("tick", tick, (System.nanoTime() - tick) / 1e6));
    }

    private synchronized void say(String what, long when, double ms) {
        out.printf(Locale.ROOT, "%s,%d,%s,%d,%.3f%n", what, at, at < 0 ? "" : scenes[Math.min(at, scenes.length - 1)], when, ms);
    }

    private BlockPos place() {
        return new BlockPos(at * APART, -60, 0);
    }

    private void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        long now = System.nanoTime();
        if (at < 0) next(mc);
        ticks++;
        Stage.look(mc, scene, place());
        var world = mc.getSingleplayerServer().overworld();
        if (ticks == 60) mc.getSingleplayerServer().execute(() -> {
            world.setDayTime(Long.getLong("zentix.lab.day", 10_200));
            scene.build(world, place());
            built = true;
        });
        if (ready == 0) {
            if (ticks < 140 || !built || !mc.levelRenderer.hasRenderedAllSections()) return;
            ready = now;
            say("rest", now, 0);
        }
        if (began == 0) {
            if (now - ready < REST * 1e9) return;
            began = now;
            say("start", now, 0);
            mc.getSingleplayerServer().execute(() -> scene.start(world, place()));
        }
        double age = (now - began) / 1e9;
        if (taken < SHOTS.length && age >= SHOTS[taken]) {
            double due = SHOTS[taken++];
            try (var picture = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                picture.writeToFile(new File(String.format(Locale.ROOT, "cost/%d-%s-%02.0f.png", at, scenes[at], due)));
            } catch (IOException x) {
                throw new UncheckedIOException(x);
            }
            say("shot", now, (System.nanoTime() - now) / 1e6);
        }
        if (age < scene.lasts()) return;
        say("end", now, 0);
        next(mc);
    }

    private void next(Minecraft mc) {
        at++;
        ticks = taken = 0;
        ready = began = 0;
        built = false;
        mc.options.hideGui = true;
        out.flush();
        if (at < scenes.length) {
            scene = LabScene.ALL.get(scenes[at]);
            return;
        }
        System.out.println("LAB cost done");
        at--;
        mc.stop();
    }
}
