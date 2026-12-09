package com.mypvpclient.mixin;

import com.mypvpclient.module.blatant.MultiTask;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Vanilla {@code handleKeybinds} swallows attack clicks while {@code isUsingItem} is true,
 * and {@code continueAttack} refuses to mine. The later use-key check is left alone so
 * letting go of right-click can still finish the eat.
 */
@Mixin(Minecraft.class)
public class MinecraftMultiTaskMixin {
	@Redirect(
			method = "handleKeybinds",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z",
					ordinal = 0))
	private boolean zeroshift$attackWhileUsing(LocalPlayer player) {
		if (!MultiTask.allowAttackWhileUsing()) {
			return player.isUsingItem();
		}
		Minecraft mc = (Minecraft) (Object) this;
		if (player.isUsingItem() && mc.gameMode != null && !mc.options.keyUse.isDown()) {
			mc.gameMode.releaseUsingItem(player);
		}
		return false;
	}

	@Redirect(
			method = "continueAttack",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
	private boolean zeroshift$mineWhileUsing(LocalPlayer player) {
		if (MultiTask.allowMineWhileUsing()) {
			return false;
		}
		return player.isUsingItem();
	}
}
