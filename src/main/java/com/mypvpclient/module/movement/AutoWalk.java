package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class AutoWalk extends Module {
	private final BooleanSetting sprint = new BooleanSetting("Sprint", this, false);
	private final BooleanSetting walkInMenus = new BooleanSetting("Walk In Menus", this, false);

	public AutoWalk() {
		super("AutoWalk", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically walks forward without holding W.");
		addSetting(sprint);
		addSetting(walkInMenus);
	}

	public static boolean forceForward() {
		AutoWalk module = ModuleManager.getModule(AutoWalk.class);
		if (module == null || !module.isEnabled()) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return false;
		}
		return mc.gui.screen() == null || module.walkInMenus.isEnabled();
	}

	@Override
	public void onTick() {
		if (!sprint.isEnabled() || !forceForward()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.player.setSprinting(true);
		}
	}
}
