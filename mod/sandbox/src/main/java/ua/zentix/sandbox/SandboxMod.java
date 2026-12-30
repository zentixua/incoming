package ua.zentix.sandbox;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/** Opens the sandbox in a client started for it ({@code tools/sandbox.sh}); in any other development client only {@link FrameQueue}. */
@Mod(value = "zentix_sandbox", dist = Dist.CLIENT)
public final class SandboxMod {
    public SandboxMod() {
        FrameQueue.hold();
        if (Boolean.getBoolean("zentix.sandbox")) Sandbox.open();
    }
}
