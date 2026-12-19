package immersivequests.mixin;

import immersivequests.fabric.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SpongeBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A sponge does not soak up water across a claim's border, so it does not empty a claim or break its kelp and seagrass. */
@Mixin(SpongeBlock.class)
public abstract class SpongeBlockMixin {
    // The test that decides, for each block around the sponge, whether to soak it up and look further
    @Inject(method = "method_49829", at = @At("HEAD"), cancellable = true)
    private static void immersivequests$stopAtClaimBorders(BlockPos sponge, Level level, BlockPos pos, CallbackInfoReturnable<Boolean> info) {
        if (!ClaimProtection.canFlow(level, sponge, pos)) info.setReturnValue(false);
    }
}
