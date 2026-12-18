package immersivequests.mixin;

import immersivequests.fabric.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fire neither burns blocks nor spreads in a team's claim. */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true)
    private void immersivequests$spareClaims(Level level, BlockPos pos, int chance, RandomSource random, int age, CallbackInfo info) {
        if (ClaimProtection.isClaimed(level, pos)) info.cancel();
    }

    @Inject(method = "getIgniteOdds(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)I", at = @At("HEAD"), cancellable = true)
    private void immersivequests$noSpreadInClaims(LevelReader level, BlockPos pos, CallbackInfoReturnable<Integer> info) {
        if (level instanceof Level found && ClaimProtection.isClaimed(found, pos)) info.setReturnValue(0);
    }
}
