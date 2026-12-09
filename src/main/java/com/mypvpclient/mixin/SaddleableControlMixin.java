package com.mypvpclient.mixin;

import com.mypvpclient.module.blatant.EntityControl;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.2 stores a saddle in {@code EquipmentSlot.SADDLE} and checks it with {@code Mob.isSaddled()}.
 * Horses, pigs, striders, camels, and nautiluses all use that method.
 * {@code ItemBasedSteering} only tracks carrot-on-a-stick boost time and has no {@code hasSaddle}.
 */
@Mixin(Mob.class)
public class SaddleableControlMixin {
	@Inject(method = "isSaddled", at = @At("HEAD"), cancellable = true)
	private void zeroshift$spoofSaddle(CallbackInfoReturnable<Boolean> cir) {
		if (EntityControl.isSaddleSpoofActive()) {
			cir.setReturnValue(true);
		}
	}
}
