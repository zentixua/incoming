package ua.zentix.fire;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import ua.zentix.base.Base;
import ua.zentix.fire.inside.Burnt;
import ua.zentix.fire.inside.Field;
import ua.zentix.fire.inside.Harm;
import ua.zentix.fire.inside.PutOut;
import ua.zentix.fire.inside.Seen;

@Mod(Base.ID)
public final class FireMod {
    public FireMod(IEventBus bus) {
        Burnt.register(bus);
        Seen.register(bus);
        Field.register(bus);
        PutOut.register(bus);
        Harm.register();
    }
}
