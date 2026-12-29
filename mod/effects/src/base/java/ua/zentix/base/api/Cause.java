package ua.zentix.base.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Who is behind an event, from its first block to its last ember. Saved with everything that goes on after it.
 *
 * @param event  one id for all that follows from one event
 * @param origin the mod whose wiring its consequences follow ({@link Consequences#register})
 * @param player who is answerable: claims are asked about them, mobs blame them; null: nobody
 * @param by     what did it: a primed TNT, a creeper; null: a block or a command. Claims are asked about it when nobody is answerable,
 *               or as the mod says ({@link Consequences#question})
 * @param may    what the world allows it
 */
public record Cause(UUID event, ResourceLocation origin, @Nullable UUID player, @Nullable EntityType<?> by, WorldRules may) {
    public static final Codec<Cause> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("event").forGetter(Cause::event),
            ResourceLocation.CODEC.fieldOf("origin").forGetter(Cause::origin),
            UUIDUtil.CODEC.optionalFieldOf("player").forGetter(c -> Optional.ofNullable(c.player)),
            // an entity of a mod that is gone reads as none: the event itself must survive
            ResourceLocation.CODEC.optionalFieldOf("by").forGetter(c -> Optional.ofNullable(c.by).map(BuiltInRegistries.ENTITY_TYPE::getKey)),
            WorldRules.CODEC.fieldOf("may").forGetter(Cause::may)
    ).apply(i, (event, origin, player, by, may) -> new Cause(event, origin, player.orElse(null), by.flatMap(BuiltInRegistries.ENTITY_TYPE::getOptional).orElse(null), may)));

    public static final StreamCodec<RegistryFriendlyByteBuf, Cause> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Cause::event,
            ResourceLocation.STREAM_CODEC, Cause::origin,
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), c -> Optional.ofNullable(c.player),
            ByteBufCodecs.optional(ByteBufCodecs.registry(Registries.ENTITY_TYPE)), c -> Optional.ofNullable(c.by),
            ByteBufCodecs.VAR_INT, c -> c.may.bits(),
            (event, origin, player, by, may) -> new Cause(event, origin, player.orElse(null), by.orElse(null), WorldRules.of(may)));

    /** A new event. */
    public static Cause of(ResourceLocation origin, @Nullable Player player, @Nullable EntityType<?> by, WorldRules may) {
        return new Cause(UUID.randomUUID(), origin, player == null ? null : player.getUUID(), by, may);
    }

    /** In a few words, for a log: whose wiring, what did it, who is answerable. */
    public String brief(ServerLevel level) {
        Player who = player(level);
        return origin + (by == null ? "" : " by " + BuiltInRegistries.ENTITY_TYPE.getKey(by)) + (player == null ? "" : " of " + (who == null ? player : who.getScoreboardName()));
    }

    /** The player, if in this world now. */
    public @Nullable Player player(ServerLevel level) {
        return player == null ? null : level.getPlayerByUUID(player);
    }

    /** Harm by this event: the player gets the kill and the blame. */
    public DamageSource damage(ServerLevel level, ResourceKey<DamageType> type) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), null, player(level));
    }
}
