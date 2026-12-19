package immersivequests.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import immersivequests.fabric.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A piston cannot push into, pull out of, move or break anything in another team's claim, nor put its head there.
 * It then acts as if the blocks were too heavy: it does not extend, or retracts without pulling.
 */
@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin {
    @WrapOperation(
        method = "moveBlocks",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;resolve()Z")
    )
    private boolean immersivequests$stopAtOtherClaims(
        PistonStructureResolver resolver, Operation<Boolean> original, Level level, BlockPos pos, Direction facing, boolean extending
    ) {
        if (!original.call(resolver)) return false;
        if (extending && !ClaimProtection.canReach(level, pos, pos.relative(facing))) return false;
        Direction push = resolver.getPushDirection();
        for (BlockPos moved : resolver.getToPush()) {
            if (!ClaimProtection.canReach(level, pos, moved) || !ClaimProtection.canReach(level, pos, moved.relative(push))) return false;
        }
        for (BlockPos broken : resolver.getToDestroy()) {
            if (!ClaimProtection.canReach(level, pos, broken)) return false;
        }
        return true;
    }
}
