package immersivequests.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import immersivequests.fabric.ClaimProtection;
import immersivequests.model.ClaimSetting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TripWireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** Tripwires in a claim ignore players who may not act there, with their arrows, thrown items and minecarts. */
@Mixin(TripWireBlock.class)
public abstract class TripWireBlockMixin {
    @ModifyExpressionValue(
        method = "checkPressed",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"
        )
    )
    private List<Entity> immersivequests$ignoreOutsiders(List<Entity> entities, Level level, BlockPos pos) {
        return entities.stream().filter(entity -> !ClaimProtection.isOutsider(entity, pos, ClaimSetting.CONTROLS)).toList();
    }
}
