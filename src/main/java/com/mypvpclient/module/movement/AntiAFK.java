package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;
import org.lwjgl.glfw.GLFW;

public class AntiAFK extends Module {
	private final NumberSetting interval = new NumberSetting("Interval Seconds", this, 30.0, 10.0, 120.0, 5.0);
	private int idleTicks;
	private boolean yawNext = true;
	private boolean yawPositive = true;

	public AntiAFK() {
		super("AntiAFK", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Performs subtle periodic movements to prevent AFK kicks.");
		addSetting(interval);
	}

	@Override
	public void onDisable() {
		idleTicks = 0;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gui.screen() != null || mc.player.input == null || !isIdle(mc)) {
			idleTicks = 0;
			return;
		}
		idleTicks++;
		int need = (int) (interval.getValue() * 20.0);
		if (idleTicks < need) {
			return;
		}
		idleTicks = 0;
		if (yawNext) {
			float nudge = yawPositive ? 2.0f : -2.0f;
			yawPositive = !yawPositive;
			mc.player.setYRot(mc.player.getYRot() + nudge);
		} else if (mc.player.onGround()) {
			mc.player.jumpFromGround();
		}
		yawNext = !yawNext;
	}

	private static boolean isIdle(Minecraft mc) {
		if (mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()) {
			return false;
		}
		Input keys = mc.player.input.keyPresses;
		return !keys.forward() && !keys.backward() && !keys.left() && !keys.right() && !keys.jump();
	}
}
