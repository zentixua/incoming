package ua.zentix.explosions;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import ua.zentix.scene.SmokeSetting;

/** The mod's settings button: how much its smoke may cost. */
@Mod(value = WorldExplosions.ID, dist = Dist.CLIENT)
public final class ExplosionsClient {
    public ExplosionsClient(ModContainer mod) { SmokeSetting.button(mod); }
}
