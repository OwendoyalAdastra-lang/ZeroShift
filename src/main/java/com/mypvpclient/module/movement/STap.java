package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

public class STap extends Module {
	private static boolean tap;

	public STap() {
		super("STap", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Taps backward briefly after hitting an opponent for clean spacing.");
	}

	public static void onAttack(LocalPlayer player, Entity target) {
		STap module = ModuleManager.getModule(STap.class);
		if (module == null || !module.isEnabled() || !(target instanceof LivingEntity)) {
			return;
		}
		if (player.input != null && player.input.keyPresses.forward()) {
			tap = true;
		}
	}

	/** Consumed once by KeyboardInput so the next movement tick steps back. */
	public static boolean consume() {
		STap module = ModuleManager.getModule(STap.class);
		if (module == null || !module.isEnabled() || !tap) {
			tap = false;
			return false;
		}
		tap = false;
		return true;
	}

	@Override
	public void onDisable() {
		tap = false;
	}
}
