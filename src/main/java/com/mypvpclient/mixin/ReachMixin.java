package com.mypvpclient.mixin;

import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.blatant.Reach;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.2 declares {@code entityInteractionRange} on {@code Player}. {@code LocalPlayer}
 * inherits it, so the hook targets Player and only replaces the local player's value.
 */
@Mixin(Player.class)
public class ReachMixin {
	@Inject(method = "entityInteractionRange", at = @At("RETURN"), cancellable = true)
	private void mypvpclient$reach(CallbackInfoReturnable<Double> cir) {
		Reach reach = ModuleManager.getModule(Reach.class);
		if (reach == null || !reach.isEnabled()) {
			return;
		}
		if (((Player) (Object) this).isLocalPlayer()) {
			cir.setReturnValue(reach.distance());
		}
	}
}
