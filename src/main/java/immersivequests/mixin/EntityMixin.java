package immersivequests.mixin;

import immersivequests.fabric.ClaimProtection;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Animals and objects in a claim take no damage caused by a player who may not act there: arrows, tridents, snowballs, potions. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "isInvulnerableTo", at = @At("RETURN"), cancellable = true)
    private void immersivequests$shieldInClaims(DamageSource source, CallbackInfoReturnable<Boolean> info) {
        if (!info.getReturnValueZ() && ClaimProtection.shields((Entity) (Object) this, source)) info.setReturnValue(true);
    }
}
