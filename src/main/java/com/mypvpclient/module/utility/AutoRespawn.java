package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import org.lwjgl.glfw.GLFW;

public class AutoRespawn extends Module {
	public AutoRespawn() {
		super("AutoRespawn", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically respawns immediately when you die.");
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !(mc.gui.screen() instanceof DeathScreen)) {
			return;
		}
		mc.player.respawn();
		mc.gui.setScreen(null);
	}
}
