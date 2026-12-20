package immersivequests.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import immersivequests.fabric.ClaimProtection;
import immersivequests.model.ClaimSetting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** Arrows of a player who may not act in a claim do not press its wooden buttons. */
@Mixin(ButtonBlock.class)
public abstract class ButtonBlockMixin {
    @ModifyExpressionValue(
        method = "checkPressed",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;")
    )
    private List<? extends AbstractArrow> immersivequests$ignoreOutsiders(List<? extends AbstractArrow> arrows, BlockState state, Level level, BlockPos pos) {
        return arrows.stream().filter(arrow -> !ClaimProtection.stopsProjectile(arrow, pos, false, ClaimSetting.CONTROLS)).toList();
    }
}
