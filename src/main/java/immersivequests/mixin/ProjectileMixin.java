package immersivequests.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import immersivequests.fabric.ClaimProtection;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A projectile of a player who may not act in a claim does nothing to the block it hits there: no broken pot, lit TNT or rung bell. */
@Mixin(Projectile.class)
public abstract class ProjectileMixin {
    @WrapOperation(
        method = "onHitBlock",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;onProjectileHit(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/entity/projectile/Projectile;)V"
        )
    )
    private void immersivequests$stopInClaims(
        BlockState state, Level level, BlockState hitState, BlockHitResult hit, Projectile projectile, Operation<Void> original
    ) {
        if (!ClaimProtection.stopsProjectile(projectile, hit.getBlockPos(), true)) original.call(state, level, hitState, hit, projectile);
    }
}
