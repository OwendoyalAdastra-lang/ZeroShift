package com.mypvpclient.mixin;

import com.mypvpclient.module.combat.ComboCounter;
import com.mypvpclient.module.combat.ShieldBreaker;
import com.mypvpclient.module.combat.WTap;
import com.mypvpclient.module.movement.STap;
import com.mypvpclient.module.render.TargetHUD;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notifies hit-based modules at the start of a local melee attack.
 * Does not cancel the attack. ShieldBreaker swaps before the attack body runs.
 */
@Mixin(Player.class)
public class PlayerAttackMixin {
	@Inject(method = "attack", at = @At("HEAD"))
	private void mypvpclient$onAttack(Entity target, CallbackInfo ci) {
		if (!((Object) this instanceof LocalPlayer player)) {
			return;
		}
		ShieldBreaker.onAttack(player, target);
		WTap.onAttack(player, target);
		STap.onAttack(player, target);
		ComboCounter.onAttack(player, target);
		TargetHUD.onAttack(player, target);
	}
}
