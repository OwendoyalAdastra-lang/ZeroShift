package com.mypvpclient.mixin;

import com.mypvpclient.module.render.Zoom;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom changes the camera FOV without writing the persisted options slider. */
@Mixin(Camera.class)
public class CameraMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void mypvpclient$zoom(CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(Zoom.apply(cir.getReturnValue()));
	}
}
