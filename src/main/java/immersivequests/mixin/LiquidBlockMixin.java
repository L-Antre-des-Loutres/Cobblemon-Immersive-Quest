package immersivequests.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import immersivequests.fabric.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lava does not turn into obsidian or cobblestone because of water across a claim's border, nor the other way round. */
@Mixin(LiquidBlock.class)
public abstract class LiquidBlockMixin {
    @WrapOperation(
        method = "shouldSpreadLiquid",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;")
    )
    private FluidState immersivequests$ignoreOtherSide(Level level, BlockPos neighbour, Operation<FluidState> original, Level liquidLevel, BlockPos pos, BlockState state) {
        return ClaimProtection.canFlow(level, pos, neighbour) ? original.call(level, neighbour) : Fluids.EMPTY.defaultFluidState();
    }
}
