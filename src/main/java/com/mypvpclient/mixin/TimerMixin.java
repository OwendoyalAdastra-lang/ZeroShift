package com.mypvpclient.mixin;

import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.blatant.Timer;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lower tick length runs the client faster. A disabled Timer leaves the vanilla result. */
@Mixin(Minecraft.class)
public class TimerMixin {
	@Inject(method = "getTickTargetMillis", at = @At("RETURN"), cancellable = true)
	private void mypvpclient$timer(float base, CallbackInfoReturnable<Float> cir) {
		Timer timer = ModuleManager.getModule(Timer.class);
		if (timer == null || !timer.isEnabled()) {
			return;
		}
		float speed = timer.speed();
		if (speed <= 0.0f) {
			return;
		}
		cir.setReturnValue(cir.getReturnValue() / speed);
	}
}
