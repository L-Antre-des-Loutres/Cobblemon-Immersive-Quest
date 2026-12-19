package immersivequests.mixin;

import immersivequests.fabric.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Redstone power from the wilderness or another team stops at a claim's border. A claim still powers the wilderness,
 * and power goes between the claims of one team. The block at pos gives power to its neighbour on the opposite side of the direction.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
    @Inject(method = "getSignal", at = @At("RETURN"), cancellable = true)
    private void immersivequests$stopSignal(BlockGetter level, BlockPos pos, Direction direction, CallbackInfoReturnable<Integer> info) {
        if (info.getReturnValueI() > 0 && blocked(level, pos, direction)) info.setReturnValue(0);
    }

    @Inject(method = "getDirectSignal", at = @At("RETURN"), cancellable = true)
    private void immersivequests$stopDirectSignal(BlockGetter level, BlockPos pos, Direction direction, CallbackInfoReturnable<Integer> info) {
        if (info.getReturnValueI() > 0 && blocked(level, pos, direction)) info.setReturnValue(0);
    }

    private static boolean blocked(BlockGetter level, BlockPos pos, Direction direction) {
        return level instanceof Level found && !ClaimProtection.canReach(found, pos, pos.relative(direction.getOpposite()));
    }
}
