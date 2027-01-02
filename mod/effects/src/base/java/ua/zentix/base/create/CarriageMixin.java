package ua.zentix.base.create;

import com.simibubi.create.content.trains.entity.Carriage;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.CreateParts;

/** A carriage that comes out of a portal is made anew from how it was last written down: without this it would be whole again, and its chests full. */
@Mixin(value = Carriage.class, remap = false)
abstract class CarriageMixin implements CreateParts.Written {
    @Shadow
    private void serialize(Entity entity) {
        throw new AssertionError();
    }

    @Override
    public void zentix$writes(Entity as) {
        serialize(as);
    }
}
