package com.mypvpclient.mixin;

import com.mypvpclient.module.blatant.TridentBoost;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.2 does not declare {@code Player.isInWaterOrRain}. TridentItem calls it, and the method
 * lives on {@code Entity}. Injecting Player would fail mixin apply. Only a player who is
 * holding a trident with TridentBoost enabled is forced wet, so other entities stay unchanged.
 */
@Mixin(Entity.class)
public class PlayerRiptideMixin {
	@Inject(method = "isInWaterOrRain", at = @At("HEAD"), cancellable = true)
	private void zeroshift$spoofRiptideWater(CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof Player player && TridentBoost.isRiptideSpoofActive(player)) {
			cir.setReturnValue(true);
		}
	}
}
