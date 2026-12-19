package immersivequests.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import immersivequests.fabric.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A player who may not act in a claim does not trample its farmland, on foot or on a mount. They still take fall damage. */
@Mixin(FarmBlock.class)
public abstract class FarmBlockMixin {
    @WrapOperation(
        method = "fallOn",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/FarmBlock;turnToDirt(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"
        )
    )
    private void immersivequests$keepClaimedFarmland(Entity entity, BlockState state, Level level, BlockPos pos, Operation<Void> original) {
        if (!ClaimProtection.isOutsider(entity, pos)) original.call(entity, state, level, pos);
    }
}
