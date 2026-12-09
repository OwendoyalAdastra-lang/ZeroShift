package com.mypvpclient.mixin;

import com.mypvpclient.module.blatant.NoCooldown;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client item-use gates. A remote server still tracks its own cooldowns. */
@Mixin(ItemCooldowns.class)
public class ItemCooldownsMixin {
	@Inject(method = "isOnCooldown", at = @At("HEAD"), cancellable = true)
	private void zeroshift$noItemCooldown(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
		if (NoCooldown.isItemCooldownBypassActive()) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "getCooldownPercent", at = @At("HEAD"), cancellable = true)
	private void zeroshift$noCooldownPercent(ItemStack stack, float partialTick, CallbackInfoReturnable<Float> cir) {
		if (NoCooldown.isItemCooldownBypassActive()) {
			cir.setReturnValue(0.0f);
		}
	}
}
