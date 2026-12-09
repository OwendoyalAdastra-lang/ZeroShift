package com.mypvpclient.mixin;

import com.mypvpclient.util.AntiCheatDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ping handling lives on the common listener, not {@code ClientPacketListener}.
 * The netty thread enters first and is rescheduled, so only the game-thread call is counted.
 */
@Mixin(ClientCommonPacketListenerImpl.class)
public class ClientCommonPacketListenerMixin {
	@Inject(method = "handlePing", at = @At("HEAD"))
	private void mypvpclient$onPing(ClientboundPingPacket packet, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (Thread.currentThread() != mc.getRunningThread()) {
			return;
		}
		AntiCheatDetector.onPingPacket();
	}
}
