package ua.zentix.explosions.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.explosions.PointBlank;

/** The packet with Point Blank's own picture and sound follows its explosion in the same call: of one shown by us nobody gets it. */
@Pseudo
@Mixin(targets = "com.vicmatskiv.pointblank.item.HurtingItem", remap = false)
abstract class PointBlankItemMixin {
    @ModifyExpressionValue(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getPlayers(Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<ServerPlayer> zentix_explosions$told(List<ServerPlayer> players) {
        return PointBlank.shown() ? List.of() : players;
    }
}
