package immersivequests.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import immersivequests.fabric.ClaimProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.stream.Collectors;

/** Explosions break no block in a team's claim, and hurt or push no entity there, players included. */
@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow
    @Final
    private Level level;

    @ModifyExpressionValue(
        method = "explode",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"
        )
    )
    private List<Entity> immersivequests$spareEntitiesInClaims(List<Entity> entities) {
        return entities.stream().filter(entity -> !ClaimProtection.isClaimed(level, entity.blockPosition())).collect(Collectors.toList());
    }

    @Inject(method = "finalizeExplosion", at = @At("HEAD"))
    private void immersivequests$spareClaims(boolean spawnParticles, CallbackInfo info) {
        ((Explosion) (Object) this).getToBlow().removeIf(pos -> ClaimProtection.isClaimed(level, pos));
    }
}
