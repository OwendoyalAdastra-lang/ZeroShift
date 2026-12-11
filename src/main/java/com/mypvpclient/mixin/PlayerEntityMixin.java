package com.mypvpclient.mixin;

import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.movement.KeepSprint;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * In 26.2, {@code Player.attack} calls {@code causeExtraKnockback}, which multiplies
 * horizontal velocity by 0.6 and calls {@code setSprinting(false)}. Restoring both at
 * the end of {@code attack} skips that slowdown for the local player.
 */
@Mixin(Player.class)
public class PlayerEntityMixin {
	@Unique
	private Vec3 mypvpclient$attackVelocity;

	@Unique
	private boolean mypvpclient$attackSprinting;

	@Inject(method = "attack", at = @At("HEAD"))
	private void mypvpclient$beforeAttack(Entity target, CallbackInfo ci) {
		Player self = (Player) (Object) this;
		KeepSprint keepSprint = ModuleManager.getModule(KeepSprint.class);
		if (!self.isLocalPlayer() || keepSprint == null || !keepSprint.isEnabled()) {
			mypvpclient$attackVelocity = null;
			return;
		}
		mypvpclient$attackVelocity = self.getDeltaMovement();
		mypvpclient$attackSprinting = self.isSprinting();
	}

	@Inject(method = "attack", at = @At("RETURN"))
	private void mypvpclient$afterAttack(Entity target, CallbackInfo ci) {
		if (mypvpclient$attackVelocity == null) {
			return;
		}
		Player self = (Player) (Object) this;
		KeepSprint keepSprint = ModuleManager.getModule(KeepSprint.class);
		double keep = keepSprint == null ? 1.0 : keepSprint.kept();
		Vec3 saved = mypvpclient$attackVelocity;
		Vec3 now = self.getDeltaMovement();
		double x = now.x + (saved.x - now.x) * keep;
		double z = now.z + (saved.z - now.z) * keep;
		self.setDeltaMovement(new Vec3(x, now.y, z));
		if (mypvpclient$attackSprinting && (keepSprint == null || keepSprint.restoresSprint())) {
			self.setSprinting(true);
		}
		mypvpclient$attackVelocity = null;
	}
}
