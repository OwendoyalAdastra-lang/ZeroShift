package com.mypvpclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.render.ESP;
import com.mypvpclient.module.render.NameTags;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.2 has no renderNameTag. Nametags are filled in extractRenderState and drawn by submitNameDisplay.
 */
@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void mypvpclient$nameTags(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
		NameTags nameTags = ModuleManager.getModule(NameTags.class);
		if (nameTags != null) {
			nameTags.extract(entity, state, partialTick);
		}
		ESP esp = ModuleManager.getModule(ESP.class);
		if (esp != null) {
			int color = esp.outlineColor(entity);
			if (color != 0) {
				state.outlineColor = color;
			}
		}
	}

	@Inject(
		method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void mypvpclient$seeThroughNameTag(EntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		NameTags nameTags = ModuleManager.getModule(NameTags.class);
		if (nameTags != null && nameTags.capture(state) && nameTags.submit(state, pose, collector, camera)) {
			ci.cancel();
		}
	}
}
