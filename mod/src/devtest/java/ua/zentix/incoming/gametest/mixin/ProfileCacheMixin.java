package ua.zentix.incoming.gametest.mixin;

import com.mojang.authlib.ProfileLookupCallback;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.GameProfileCache;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;

/** The server of tests knows no player names; Open Parties and Claims asks for them at its start and stops without. Beside it: a list with nobody on it. */
@Mixin(MinecraftServer.class)
abstract class ProfileCacheMixin {
    @Unique
    private GameProfileCache incoming$nobody;

    @Inject(method = "getProfileCache", at = @At("RETURN"), cancellable = true)
    private void incoming$knowsNobody(CallbackInfoReturnable<GameProfileCache> cir) {
        if (cir.getReturnValue() != null || !ModList.get().isLoaded("openpartiesandclaims")) return;
        if (incoming$nobody == null) incoming$nobody = new GameProfileCache((String[] names, ProfileLookupCallback callback) -> {}, new File("nobody.json"));
        cir.setReturnValue(incoming$nobody);
    }
}
