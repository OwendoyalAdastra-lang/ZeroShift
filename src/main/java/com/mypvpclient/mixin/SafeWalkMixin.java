package com.mypvpclient.mixin;

import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.movement.SafeWalk;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.2 has no clipAtLedge. {@code Player.isStayingOnGroundSurface()} is the
 * sneak check that stops a step off a block edge.
 */
@Mixin(Player.class)
public class SafeWalkMixin {
	@Inject(method = "isStayingOnGroundSurface", at = @At("HEAD"), cancellable = true)
	private void mypvpclient$safeWalk(CallbackInfoReturnable<Boolean> cir) {
		SafeWalk safeWalk = ModuleManager.getModule(SafeWalk.class);
		if (safeWalk == null || !safeWalk.isEnabled()) {
			return;
		}
		Player self = (Player) (Object) this;
		if (!self.isLocalPlayer() || !self.onGround()) {
			return;
		}
		if (safeWalk.onlyWhileMoving()) {
			if (!(self instanceof LocalPlayer local) || local.input == null) {
				return;
			}
			Vec2 move = local.input.getMoveVector();
			if (move.x == 0.0f && move.y == 0.0f) {
				return;
			}
		}
		cir.setReturnValue(true);
	}
}
