package com.mypvpclient.mixin;

import com.mypvpclient.alt.AltManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The login hello is built on the connect worker from {@code Minecraft.getUser()}
 * after this method starts the thread. Refresh the offline session here, on the client thread, first.
 */
@Mixin(ConnectScreen.class)
public class ConnectScreenMixin {
	@Inject(method = "startConnecting", at = @At("HEAD"))
	private static void zeroshift$prepareOfflineSession(
			Screen parent,
			Minecraft minecraft,
			ServerAddress address,
			ServerData server,
			boolean quickPlay,
			TransferState transfer,
			CallbackInfo ci) {
		AltManager.prepareForConnect();
	}
}
