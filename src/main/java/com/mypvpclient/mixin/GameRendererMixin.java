package com.mypvpclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.render.NoHurtCam;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.2 kept {@code bobHurt}, but it now takes the camera state and a pose stack.
 */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	private void mypvpclient$noHurtCam(CameraRenderState state, PoseStack poseStack, CallbackInfo ci) {
		NoHurtCam noHurtCam = ModuleManager.getModule(NoHurtCam.class);
		if (noHurtCam != null && noHurtCam.isEnabled() && noHurtCam.cancelsShake()) {
			ci.cancel();
		}
	}
}
