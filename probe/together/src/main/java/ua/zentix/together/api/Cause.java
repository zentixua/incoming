package ua.zentix.together.api;

import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Who is behind an event, from the first block to the last ember. {@code origin}: the mod whose wiring its consequences follow. */
public record Cause(UUID event, ResourceLocation origin, @Nullable UUID player, WorldRules may) {}
