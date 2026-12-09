package com.mypvpclient.mixin;

import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.blatant.NoClip;
import com.mypvpclient.module.movement.NoSlow;
import com.mypvpclient.module.render.Freecam;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.2 slows item use inside {@code LocalPlayer.itemUseSpeedMultiplier}, which reads
 * {@code UseEffects.speedMultiplier} (0.2) while scaling a copy of {@code ClientInput}.
 * {@code moveVector} is protected and rebuilt every tick, so the replacement has to happen here.
 */
@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
	@Inject(method = "itemUseSpeedMultiplier", at = @At("HEAD"), cancellable = true)
	private void mypvpclient$itemUseSpeed(CallbackInfoReturnable<Float> cir) {
		NoSlow noSlow = ModuleManager.getModule(NoSlow.class);
		if (noSlow == null || !noSlow.isEnabled() || noSlow.isLegitJumpEat()) {
			return;
		}
		cir.setReturnValue(noSlow.speedMultiplier());
	}

	/**
	 * 26.2 pushes the client player out of blocks with the private two-argument
	 * {@code moveTowardsClosestSpace(double, double)}. {@code Player.tick} clears
	 * {@code noPhysics} before that call, so cancel it while NoClip or Freecam is on.
	 */
	@Inject(method = "moveTowardsClosestSpace(DD)V", at = @At("HEAD"), cancellable = true)
	private void mypvpclient$cancelBlockPush(double x, double z, CallbackInfo ci) {
		if (NoClip.isActiveFor((Entity) (Object) this)) {
			ci.cancel();
			return;
		}
		Freecam freecam = ModuleManager.getModule(Freecam.class);
		if (freecam != null && freecam.isActive()) {
			ci.cancel();
		}
	}
}
