package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class AutoSprint extends Module {
	public AutoSprint() {
		super("AutoSprint", Category.MOVEMENT, GLFW.GLFW_KEY_G);
		setDescription("Automatically sprints whenever moving forward.");
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		// hasForwardImpulse is the 26.2 equivalent of forwardSpeed > 0.
		if (mc.player.input.hasForwardImpulse() && !mc.player.isShiftKeyDown() && !mc.player.horizontalCollision) {
			mc.player.setSprinting(true);
		}
	}
}
