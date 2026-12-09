package com.mypvpclient.mixin;

import com.mypvpclient.module.blatant.NoClip;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code Player.tick} sets {@code noPhysics} from {@code isSpectator()} before movement.
 * Forcing it again at the start of {@code move} keeps the collision pass from running.
 */
@Mixin(Entity.class)
public class EntityNoClipMixin {
	@Inject(method = "move", at = @At("HEAD"))
	private void zeroshift$forceNoClip(MoverType type, Vec3 movement, CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (NoClip.isActiveFor(self)) {
			self.noPhysics = true;
		}
	}
}
