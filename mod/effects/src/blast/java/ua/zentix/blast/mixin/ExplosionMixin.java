package ua.zentix.blast.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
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
import ua.zentix.blast.run.Charges;
import ua.zentix.blast.run.Rays;
import ua.zentix.blast.run.Sight;

/** An explosion that is ours: its rays ask each place once ({@link Rays}), its look at the bodies holds the chunks ({@link Sight}); any other runs as it is. */
@Mixin(Explosion.class)
abstract class ExplosionMixin implements Sight.Seeing {
    @Shadow
    @Final
    private Level level;
    @Shadow
    @Final
    private Entity source;
    /** How many TNT it is. */
    @Unique
    private int zentix$many;
    @Unique
    private @Nullable Rays zentix$rays;
    @Unique
    private @Nullable Sight zentix$sight;

    @Inject(method = "explode", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Sets;newHashSet()Ljava/util/HashSet;", remap = false))
    private void zentix$begin(CallbackInfo ci) {
        zentix$rays = Rays.of(level, (Explosion) (Object) this);
    }

    /** The end of the outermost loop, asked before its first turn: none is left when ours have been cast. Lithium changes the same number and has none of the game's rays left either. */
    @ModifyExpressionValue(method = "explode", at = @At(value = "CONSTANT", args = "intValue=16", ordinal = 1), require = 0)
    private int zentix$cast(int turns, @Local Set<BlockPos> list) {
        return zentix$rays != null && list != null && zentix$rays.cast(level, (Explosion) (Object) this, list) ? 0 : turns;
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
            zentix$many = Charges.of(source);
            zentix$sight = Sight.of(level, ((Explosion) (Object) this).center(), ((Explosion) (Object) this).radius());
        }
        zentix$rays = null;
    }

    @WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Explosion;getSeenPercent(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/Entity;)F"))
    private float zentix$share(Vec3 at, Entity body, Operation<Float> count) {
        return zentix$sight == null ? count.call(at, body) : zentix$sight.share(at, body, count);
    }

    /** Lit TNT cannot be hurt: how open it is would be counted for nothing, and is once more for its push. */
    @WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/ExplosionDamageCalculator;getEntityDamageAmount(Lnet/minecraft/world/level/Explosion;Lnet/minecraft/world/entity/Entity;)F"))
    private float zentix$harm(ExplosionDamageCalculator rules, Explosion x, Entity body, Operation<Float> count) {
        return zentix$sight != null && body.getClass() == PrimedTnt.class ? 0 : count.call(rules, x, body);
    }

    /** TNT that counts for many pushes like as many in one place: each would push as much, since nothing moves between them. Living bodies are not on this list. */
    @ModifyExpressionValue(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/ExplosionDamageCalculator;getKnockbackMultiplier(Lnet/minecraft/world/entity/Entity;)F"))
    private float zentix$push(float one) {
        return zentix$many > 1 ? one * zentix$many : one;
    }

    @WrapOperation(method = "getSeenPercent", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private static BlockHitResult zentix$line(Level in, ClipContext line, Operation<BlockHitResult> ask) {
        return Sight.line(in, line, ask);
    }

    @Inject(method = "explode", at = @At("RETURN"))
    private void zentix$seen(CallbackInfo ci) {
        if (zentix$sight != null) zentix$sight.done();
        zentix$sight = null;
    }

    @Override
    public @Nullable Sight zentix$sight() {
        return zentix$sight;
    }
}
