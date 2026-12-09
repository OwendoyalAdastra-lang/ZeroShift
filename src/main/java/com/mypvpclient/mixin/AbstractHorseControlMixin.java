package com.mypvpclient.mixin;

import com.mypvpclient.module.blatant.EntityControl;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.2 horses do not declare {@code isSaddled}. That check lives on {@link net.minecraft.world.entity.Mob}.
 * Tamed state is still on {@code AbstractHorse}, and the client uses it before it will steer.
 */
@Mixin(AbstractHorse.class)
public class AbstractHorseControlMixin {
	@Inject(method = "isTamed", at = @At("HEAD"), cancellable = true)
	private void zeroshift$spoofTamed(CallbackInfoReturnable<Boolean> cir) {
		if (EntityControl.isSaddleSpoofActive()) {
			cir.setReturnValue(true);
		}
	}
}
