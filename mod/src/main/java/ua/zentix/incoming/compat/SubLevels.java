package ua.zentix.incoming.compat;

import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Craft;
import ua.zentix.incoming.util.Terrain;

import java.util.UUID;

/** What aiming asks of Sable's craft beyond {@link Craft}. */
public final class SubLevels {
    private SubLevels() {}

    /**
     * A craft at plot point {@code plotPos} is visible from {@code from}: the ray to its world position hits neither world
     * blocks nor another craft — hitting the craft itself means seeing it (with Sable, {@code Level.clip} returns craft hits
     * in its plot coordinates). Ready chunks only ({@link Terrain#readyAlong}).
     */
    public static boolean visibleFrom(ServerLevel level, Vec3 from, Vec3 plotPos) {
        SubLevelAccess craft = Craft.containing(level, plotPos);
        if (craft == null) return false;
        Vec3 to = Craft.toWorld(level, plotPos);
        if (!Terrain.readyAlong(level, from, to)) return false;
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (hit.getType() == HitResult.Type.MISS) return true;
        SubLevelAccess struck = Craft.containing(level, hit.getLocation());
        UUID id = Craft.uniqueId(craft);
        return struck != null && id != null && id.equals(Craft.uniqueId(struck));
    }

    /** Craft name for the interface. */
    public static Component describe(@Nullable SubLevelAccess subLevel) {
        String name = subLevel == null ? null : Craft.name(subLevel);
        return name == null || name.isBlank()
                ? Component.translatable("incoming.target.aircraft")
                : Component.translatable("incoming.target.aircraft.named", name);
    }
}
