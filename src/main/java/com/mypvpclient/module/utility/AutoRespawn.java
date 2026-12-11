package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import org.lwjgl.glfw.GLFW;

public class AutoRespawn extends Module {
	private final NumberSetting delayTicks = new NumberSetting("Delay Ticks", this, 0.0, 0.0, 40.0, 1.0);
	private int waited;

	public AutoRespawn() {
		super("AutoRespawn", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically respawns immediately when you die.");
		addSetting(delayTicks);
	}

	@Override
	public void onDisable() {
		waited = 0;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !(mc.gui.screen() instanceof DeathScreen)) {
			waited = 0;
			return;
		}
		if (waited < (int) delayTicks.getValue()) {
			waited++;
			return;
		}
		mc.player.respawn();
		mc.gui.setScreen(null);
		waited = 0;
	}
}
