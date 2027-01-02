package ua.zentix.lab.client;

import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import ua.zentix.blast.run.Bursts;
import ua.zentix.fire.Fires;
import ua.zentix.lab.LabScene;
import ua.zentix.sandbox.Command;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.sandbox.SandboxPart;
import ua.zentix.scene.Scene;
import ua.zentix.world.WorldLaws;

/**
 * The parts' scenes in the sandbox: {@code lab <scene> [cam]} plays a {@link LabScene} at a new place, seen from the scene's own eye, with {@code cam}
 * from the sandbox's camera; time: from its start. {@code law old|new}: whose word it is from now on what a burst takes of what is built ({@link Bursts#on}), for the same scene by both ways in one game; the
 * engine must be there: {@code ORG_GRADLE_PROJECT_law=new tools/sandbox.sh start}.
 */
@SandboxPart.Here
public final class LabPart implements SandboxPart {
    /** A new site is out of the frame of the one before. */
    private static final int STEP = 320;

    /** The tick of the last {@link #clear}. */
    private int cleared = -20;

    @Override
    public String name() {
        return "lab";
    }

    @Override
    public Set<String> effects() {
        return Set.of("lab");
    }

    @Override
    public Set<String> actions() {
        return Set.of("law");
    }

    @Override
    public void check(Command c) {
        if (c.verb().equals("law")) {
            c.need(1, 1);
            c.oneOf(0, "old", "new");
            if (!WorldLaws.ON && !"new".equals(System.getProperty("zentix.law"))) throw new IllegalArgumentException("no engine in this game: ORG_GRADLE_PROJECT_law=new tools/sandbox.sh start");
            return;
        }
        c.need(1, 2);
        if (c.args().size() > 1) c.oneOf(1, "cam");
        if (!LabScene.ALL.containsKey(c.args().getFirst()))
            throw new IllegalArgumentException("no lab scene " + c.args().getFirst() + "; there are " + new TreeSet<>(LabScene.ALL.keySet()));
    }

    @Override
    public void run(Command c, Sandbox box) {
        if (c.verb().equals("law")) {
            box.onServer(server -> Bursts.on = c.args().getFirst().equals("new"));
            return;
        }
        LabScene scene = LabScene.ALL.get(c.args().getFirst());
        box.sameAir();
        box.freshSite(STEP);
        BlockPos at = BlockPos.containing(box.site());
        if (c.args().size() > 1) box.placeCamera();
        else {
            Vec3 o = Vec3.atLowerCornerOf(at), eye = scene.eye().add(o), to = scene.target().add(o);
            box.server(String.format(Locale.ROOT, "tp %s %.2f %.2f %.2f facing %.2f %.2f %.2f", Minecraft.getInstance().player.getGameProfile().getName(),
                    eye.x, eye.y - 1.62, eye.z, to.x, to.y, to.z));
        }
        box.onSite(() -> box.onServer(server -> {
            // the eye may be far outside the land it keeps
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) server.overworld().setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, true);
            scene.build(server.overworld(), at);
        }), 40, Minecraft.getInstance().levelRenderer::hasRenderedAllSections,
                () -> box.effect(server -> scene.start(server.overworld(), at)));
    }

    @Override
    public void clear(Sandbox box) {
        Scene.clear();
        box.onServer(Fires::out);
        cleared = box.tick();
    }

    /** Until the players know that the fires are out they still smoke. */
    @Override
    public void tick(Sandbox box) {
        if (box.tick() - cleared < 20 && Double.isNaN(box.age(0))) Scene.clear();
    }

    @Override
    public boolean everyStep() {
        return Scene.exact();
    }
}
