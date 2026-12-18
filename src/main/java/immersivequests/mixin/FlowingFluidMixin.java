package immersivequests.mixin;

import immersivequests.fabric.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A claimed chunk keeps its water and lava: nothing flows in or out of it, even to another chunk of the same team. */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {
    @Inject(method = "canSpreadTo", at = @At("HEAD"), cancellable = true)
    private void immersivequests$stopAtClaimBorders(
        BlockGetter level, BlockPos from, BlockState fromState, Direction direction, BlockPos to, BlockState toState,
        FluidState toFluid, Fluid fluid, CallbackInfoReturnable<Boolean> info
    ) {
        if (level instanceof Level found && !ClaimProtection.canFlow(found, from, to)) info.setReturnValue(false);
    }
}
