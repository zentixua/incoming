package ua.zentix.sandbox;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/** Opens the sandbox in a client started for it ({@code tools/sandbox.sh}); in any other game nothing happens. */
@Mod(value = "zentix_sandbox", dist = Dist.CLIENT)
public final class SandboxMod {
    public SandboxMod() {
        if (Boolean.getBoolean("zentix.sandbox")) Sandbox.open();
    }
}
