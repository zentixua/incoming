package ua.zentix.blast.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.blast.run.Rays;
import ua.zentix.blast.run.Sight;

/** An explosion that is ours: its rays ask each place once ({@link Rays}), its look at the bodies holds the chunks ({@link Sight}); any other runs as it is. */
@Mixin(Explosion.class)
abstract class ExplosionMixin implements Sight.Seeing {
    @Shadow
    @Final
    private Level level;
    @Unique
    private @Nullable Rays zentix$rays;
    @Unique
    private @Nullable Sight zentix$sight;

    @Inject(method = "explode", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Sets;newHashSet()Ljava/util/HashSet;", remap = false))
    private void zentix$begin(CallbackInfo ci) {
        zentix$rays = Rays.of(level, (Explosion) (Object) this);
    }

    @WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState zentix$state(Level in, BlockPos p, Operation<BlockState> ask) {
        return zentix$rays == null ? ask.call(in, p) : zentix$rays.state(in, p, ask);
    }

    @WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"))
    private FluidState zentix$fluid(Level in, BlockPos p, Operation<FluidState> ask) {
        return zentix$rays == null ? ask.call(in, p) : zentix$rays.fluid(in, p, ask);
    }

    @WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/ExplosionDamageCalculator;getBlockExplosionResistance(Lnet/minecraft/world/level/Explosion;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)Ljava/util/Optional;"))
    private Optional<Float> zentix$resists(ExplosionDamageCalculator rules, Explosion x, BlockGetter in, BlockPos p, BlockState s, FluidState f, Operation<Optional<Float>> ask) {
        return zentix$rays == null ? ask.call(rules, x, in, p, s, f) : zentix$rays.resists(rules, x, in, p, s, f, ask);
    }

    @WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/ExplosionDamageCalculator;shouldBlockExplode(Lnet/minecraft/world/level/Explosion;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;F)Z"))
    private boolean zentix$lists(ExplosionDamageCalculator rules, Explosion x, BlockGetter in, BlockPos p, BlockState s, float left, Operation<Boolean> ask) {
        return zentix$rays == null ? ask.call(rules, x, in, p, s, left) : zentix$rays.lists(rules, x, in, p, s, left, ask);
    }

    @Inject(method = "explode", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/ObjectArrayList;addAll(Ljava/util/Collection;)Z", remap = false))
    private void zentix$end(CallbackInfo ci) {
        if (zentix$rays != null) {
            zentix$rays.done();
            zentix$sight = Sight.of(level);
        }
        zentix$rays = null;
    }

    @WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Explosion;getSeenPercent(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/Entity;)F"))
    private float zentix$share(Vec3 at, Entity body, Operation<Float> count) {
        return zentix$sight == null ? count.call(at, body) : zentix$sight.share(at, body, count);
    }

    @WrapOperation(method = "getSeenPercent", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private static BlockHitResult zentix$line(Level in, ClipContext line, Operation<BlockHitResult> ask) {
        return Sight.line(in, line, ask);
    }

    @Inject(method = "explode", at = @At("RETURN"))
    private void zentix$seen(CallbackInfo ci) {
        zentix$sight = null;
    }

    @Override
    public @Nullable Sight zentix$sight() {
        return zentix$sight;
    }
}
