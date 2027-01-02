package ua.zentix.lab.client;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.Base;
import ua.zentix.lab.Burst;
import ua.zentix.sandbox.Command;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.sandbox.SandboxPart;
import ua.zentix.scene.Scene;

/**
 * {@code burst <inside|wall|post> <1|4|19> <today|law|ahead> [brick] [changed] [first] [cold] [twice] [heard] [cam]}: the trial of the new law of bursts ({@link Burst}). Time: from the lit fuse, which burns four
 * seconds. {@code heard}: a take of the sound alone, whose smoke is not worked: where every step of it is waited for the world would go slower than the clock, and the sound with it. {@code cam}: from the sandbox's camera, else always from the same place.
 */
@SandboxPart.Here
public final class BurstPart implements SandboxPart {
    private static final int STEP = 320;
    private static final Vec3 EYE = new Vec3(-4, 8, -15), TO = new Vec3(8, 4, 3);

    @Override
    public String name() {
        return "burst";
    }

    @Override
    public Set<String> effects() {
        return Set.of("burst");
    }

    @Override
    public void check(Command c) {
        c.need(3, 10);
        c.oneOf(0, "inside", "wall", "post");
        double kg = c.number(1);
        if (!(kg > 0) || kg > 100) throw new IllegalArgumentException("burst: kilograms, up to 100");
        c.oneOf(2, "today", "law", "ahead");
        for (int i = 3; i < c.args().size(); i++) c.oneOf(i, "brick", "changed", "first", "cold", "twice", "heard", "cam");
    }

    private boolean heard;

    @Override
    public void tick(Sandbox box) {
        if (!heard) return;
        // the smoke alone: Scene.clear would take the sounds on their way too
        try {
            var host = Scene.class.getDeclaredMethod("host");
            host.setAccessible(true);
            ((Scene.Host) host.invoke(null)).matter().reset();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void clear(Sandbox box) {
        heard = false;
        box.onServer(server -> Burst.stop());
    }

    @Override
    public void run(Command c, Sandbox box) {
        List<String> more = c.args().subList(3, c.args().size());
        Burst.Take take = new Burst.Take(Burst.Place.valueOf(c.args().get(0).toUpperCase(Locale.ROOT)), c.number(1), Burst.Way.valueOf(c.args().get(2).toUpperCase(Locale.ROOT)), more.stream().filter(w -> !w.equals("heard") && !w.equals("cam")).collect(Collectors.toSet()));
        heard = more.contains("heard");
        box.sameAir();
        box.freshSite(STEP);
        BlockPos at = BlockPos.containing(box.site());
        if (more.contains("cam")) box.placeCamera();
        else {
            Vec3 o = Vec3.atLowerCornerOf(at), eye = EYE.add(o), to = TO.add(o);
            box.server(String.format(Locale.ROOT, "tp %s %.2f %.2f %.2f facing %.2f %.2f %.2f", Minecraft.getInstance().player.getGameProfile().getName(), eye.x, eye.y - 1.62, eye.z, to.x, to.y, to.z));
        }
        CompletableFuture<Void> ready = new CompletableFuture<>();
        box.onSite(() -> box.onServer(server -> {
            Burst.build(server.overworld(), at, take);
            Burst.ready(server.overworld(), at, take).whenComplete((v, x) -> {
                if (x != null) Base.LOG.error("BURST: the law has failed", x);
                ready.complete(null);
            });
        }), 40, () -> ready.isDone() && Minecraft.getInstance().levelRenderer.hasRenderedAllSections(), () -> box.effect(server -> Burst.light(server.overworld(), at, take)));
    }
}
