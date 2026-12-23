package ua.zentix.incoming.scenario;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import ua.zentix.lab.LabScene;

/** Scenes of the libraries' lab in the sandbox. The lab is there only in the sandbox's run (mod/build.gradle), so it is named only here. */
final class SandboxLab {
    private SandboxLab() {}

    static LabScene scene(String name) {
        LabScene s = LabScene.ALL.get(name);
        if (s == null) throw new IllegalArgumentException("no lab scene " + name + "; there are " + new java.util.TreeSet<>(LabScene.ALL.keySet()));
        return s;
    }

    /** The server's command that puts the player where the scene is looked at from. */
    static String eye(String name, String player, BlockPos at) {
        Vec3 o = Vec3.atLowerCornerOf(at), eye = scene(name).eye().add(o), to = scene(name).target().add(o);
        return String.format(Locale.ROOT, "tp %s %.2f %.2f %.2f facing %.2f %.2f %.2f", player, eye.x, eye.y - 1.62, eye.z, to.x, to.y, to.z);
    }
}
