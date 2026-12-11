package com.mypvpclient.mixin;

import com.mypvpclient.module.movement.AutoWalk;
import com.mypvpclient.module.render.AutoBaseFinder;
import com.mypvpclient.module.movement.InvMove;
import com.mypvpclient.module.movement.STap;
import com.mypvpclient.util.RotationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.2 has no forwardImpulse. KeyboardInput.tick rebuilds keyPresses and the
 * protected moveVector from real keys, so movement modules overwrite both here.
 */
@Mixin(KeyboardInput.class)
public class KeyboardInputMixin extends ClientInput {
	@Inject(method = "tick", at = @At("RETURN"))
	private void mypvpclient$applyMovement(CallbackInfo ci) {
		Input next = this.keyPresses;
		Input inventory = InvMove.override(next);
		if (inventory != null) {
			next = inventory;
		}
		if (AutoWalk.forceForward()) {
			next = new Input(true, false, next.left(), next.right(), next.jump(), next.shift(), next.sprint());
		}
		if (STap.consume()) {
			next = new Input(false, true, next.left(), next.right(), next.jump(), next.shift(), next.sprint());
		}
		Input steered = AutoBaseFinder.steer();
		if (steered != null) {
			next = steered;
		}
		if (next != this.keyPresses) {
			this.keyPresses = next;
			this.moveVector = moveVector(next);
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && RotationManager.isMoveFix()) {
			this.moveVector = RotationManager.fixMovement(this.moveVector, mc.player.getYRot());
		}
	}

	private static Vec2 moveVector(Input input) {
		float forward = input.forward() == input.backward() ? 0.0f : (input.forward() ? 1.0f : -1.0f);
		float strafe = input.left() == input.right() ? 0.0f : (input.left() ? 1.0f : -1.0f);
		float lengthSqr = forward * forward + strafe * strafe;
		if (lengthSqr > 1.0f) {
			float length = Mth.sqrt(lengthSqr);
			forward /= length;
			strafe /= length;
		}
		return new Vec2(strafe, forward);
	}
}
