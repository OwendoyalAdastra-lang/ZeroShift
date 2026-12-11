package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;
import org.lwjgl.glfw.GLFW;

public class AutoSprint extends Module {
	private final BooleanSetting allDirections = new BooleanSetting("All Directions", this, false);
	private final BooleanSetting allowSneak = new BooleanSetting("Allow Sneak", this, false);
	private final BooleanSetting intoWalls = new BooleanSetting("Into Walls", this, false);

	public AutoSprint() {
		super("AutoSprint", Category.MOVEMENT, GLFW.GLFW_KEY_G);
		setDescription("Automatically sprints whenever moving forward.");
		addSetting(allDirections);
		addSetting(allowSneak);
		addSetting(intoWalls);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		// hasForwardImpulse is the 26.2 equivalent of forwardSpeed > 0.
		boolean moving = mc.player.input.hasForwardImpulse();
		if (allDirections.isEnabled()) {
			Input keys = mc.player.input.keyPresses;
			moving = keys != null && (keys.forward() || keys.backward() || keys.left() || keys.right());
		}
		boolean sneaking = mc.player.isShiftKeyDown() && !allowSneak.isEnabled();
		boolean blocked = mc.player.horizontalCollision && !intoWalls.isEnabled();
		if (moving && !sneaking && !blocked) {
			mc.player.setSprinting(true);
		}
	}
}
