package immersivequests.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import immersivequests.fabric.ClaimProtection;
import immersivequests.model.ClaimSetting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** Pressure plates in a claim ignore players who may not act there, with their arrows, thrown items and minecarts. */
@Mixin(BasePressurePlateBlock.class)
public abstract class BasePressurePlateBlockMixin {
    @ModifyExpressionValue(
        method = "getEntityCount",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"
        )
    )
    private static List<? extends Entity> immersivequests$ignoreOutsiders(List<? extends Entity> entities, Level level, AABB box, Class<?> type) {
        BlockPos plate = BlockPos.containing(box.getCenter());
        return entities.stream().filter(entity -> !ClaimProtection.isOutsider(entity, plate, ClaimSetting.CONTROLS)).toList();
    }
}
