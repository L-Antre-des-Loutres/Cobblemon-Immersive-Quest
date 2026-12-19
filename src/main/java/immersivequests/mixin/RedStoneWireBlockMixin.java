package immersivequests.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import immersivequests.fabric.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Redstone dust reads the power of the dust next to it directly: dust beyond a claim border it may not take power from looks like air. */
@Mixin(RedStoneWireBlock.class)
public abstract class RedStoneWireBlockMixin {
    @WrapOperation(
        method = "calculateTargetStrength",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")
    )
    private BlockState immersivequests$hideOtherClaims(Level level, BlockPos neighbour, Operation<BlockState> original, Level wireLevel, BlockPos wire) {
        return ClaimProtection.canReach(level, neighbour, wire) ? original.call(level, neighbour) : Blocks.AIR.defaultBlockState();
    }
}
