package com.mypvpclient.mixin;

import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.combat.Velocity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.2 renamed the Yarn handler {@code ClientPlayNetworkHandler.onEntityVelocityUpdate}
 * to {@code ClientPacketListener.handleSetEntityMotion}.
 */
@Mixin(ClientPacketListener.class)
public class ClientPlayNetworkHandlerMixin {
	@Inject(method = "handleSetEntityMotion", at = @At("HEAD"), cancellable = true)
	private void mypvpclient$onEntityVelocityUpdate(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		// Let PacketUtils.ensureRunningOnSameThread reschedule, then handle the game-thread call.
		if (Thread.currentThread() != mc.getRunningThread()) {
			return;
		}
		if (mc.player == null || packet.id() != mc.player.getId()) {
			return;
		}

		Velocity velocity = ModuleManager.getModule(Velocity.class);
		if (velocity == null || !velocity.isEnabled()) {
			return;
		}

		ci.cancel();
		double horizontal = velocity.getHorizontal();
		double vertical = velocity.getVertical();
		if (horizontal == 0.0 && vertical == 0.0) {
			return;
		}

		Vec3 movement = packet.movement();
		mc.player.lerpMotion(new Vec3(movement.x * horizontal, movement.y * vertical, movement.z * horizontal));
	}
}
