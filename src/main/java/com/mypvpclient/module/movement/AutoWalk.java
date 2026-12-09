package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class AutoWalk extends Module {
	public AutoWalk() {
		super("AutoWalk", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically walks forward without holding W.");
	}

	public static boolean forceForward() {
		AutoWalk module = ModuleManager.getModule(AutoWalk.class);
		if (module == null || !module.isEnabled()) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.gui.screen() == null;
	}
}
