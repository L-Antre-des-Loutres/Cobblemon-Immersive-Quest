package immersivequests.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import immersivequests.fabric.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Concrete powder does not harden because of water across a claim's border. */
@Mixin(ConcretePowderBlock.class)
public abstract class ConcretePowderBlockMixin {
    @WrapOperation(
        method = "touchesLiquid",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")
    )
    private static BlockState immersivequests$ignoreOtherSide(BlockGetter level, BlockPos neighbour, Operation<BlockState> original, BlockGetter powderLevel, BlockPos pos) {
        if (level instanceof Level found && !ClaimProtection.canFlow(found, pos, neighbour)) return Blocks.AIR.defaultBlockState();
        return original.call(level, neighbour);
    }
}
