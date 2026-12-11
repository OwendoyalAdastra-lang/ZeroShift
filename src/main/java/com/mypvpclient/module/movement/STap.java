package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

public class STap extends Module {
	private final NumberSetting ticks = new NumberSetting("Ticks", this, 1.0, 1.0, 5.0, 1.0);
	private static int left;

	public STap() {
		super("STap", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Taps backward briefly after hitting an opponent for clean spacing.");
		addSetting(ticks);
	}

	public static void onAttack(LocalPlayer player, Entity target) {
		STap module = ModuleManager.getModule(STap.class);
		if (module == null || !module.isEnabled() || !(target instanceof LivingEntity)) {
			return;
		}
		if (player.input != null && player.input.keyPresses.forward()) {
			left = (int) module.ticks.getValue();
		}
	}

	/** Consumed by KeyboardInput so the next movement ticks step back. */
	public static boolean consume() {
		STap module = ModuleManager.getModule(STap.class);
		if (module == null || !module.isEnabled() || left <= 0) {
			left = 0;
			return false;
		}
		left--;
		return true;
	}

	@Override
	public void onDisable() {
		left = 0;
	}
}
