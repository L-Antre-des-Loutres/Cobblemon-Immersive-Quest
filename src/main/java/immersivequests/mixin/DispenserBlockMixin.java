package immersivequests.mixin;

import immersivequests.fabric.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A dispenser facing another team's claim keeps its item and clicks, like an empty one.
 * Droppers have their own code and are not stopped: they only throw items or fill containers.
 */
@Mixin(DispenserBlock.class)
public abstract class DispenserBlockMixin {
    @Inject(method = "dispenseFrom", at = @At("HEAD"), cancellable = true)
    private void immersivequests$stopAtOtherClaims(ServerLevel level, BlockState state, BlockPos pos, CallbackInfo info) {
        if (!ClaimProtection.canReach(level, pos, pos.relative(state.getValue(DispenserBlock.FACING)))) {
            level.levelEvent(LevelEvent.SOUND_DISPENSER_FAIL, pos, 0);
            info.cancel();
        }
    }
}
