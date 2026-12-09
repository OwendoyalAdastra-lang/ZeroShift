package com.mypvpclient.mixin;

import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.render.Freecam;
import com.mypvpclient.util.RotationManager;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The one-argument and two-argument send methods both call this overload.
 */
@Mixin(Connection.class)
public class ConnectionMixin {
	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V", at = @At("HEAD"), cancellable = true)
	private void zeroshift$holdPosition(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
		if (!(packet instanceof ServerboundMovePlayerPacket move)) {
			return;
		}
		Freecam freecam = ModuleManager.getModule(Freecam.class);
		if (freecam != null && freecam.isActive()) {
			ci.cancel();
			return;
		}
		if (move.hasRotation() && RotationManager.isSilent()) {
			MovePacketAccessor accessor = (MovePacketAccessor) move;
			accessor.setYRot(RotationManager.getYaw());
			accessor.setXRot(RotationManager.getPitch());
		}
	}
}
