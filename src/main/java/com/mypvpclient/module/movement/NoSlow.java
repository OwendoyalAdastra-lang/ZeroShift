package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.lwjgl.glfw.GLFW;

public class NoSlow extends Module {
	private final BooleanSetting legitJumpEat = new BooleanSetting("Legit Jump-Eat", this, true);
	private final NumberSetting speedMultiplier = new NumberSetting("Speed Multiplier", this, 0.2, 0.2, 1.0, 0.1);

	public NoSlow() {
		super("NoSlow", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Preserves movement momentum while eating, drinking, or bowing.");
		addSetting(legitJumpEat);
		addSetting(speedMultiplier);
	}

	public boolean isLegitJumpEat() {
		return legitJumpEat.isEnabled();
	}

	public float speedMultiplier() {
		return (float) speedMultiplier.getValue();
	}

	@Override
	public void onTick() {
		if (!legitJumpEat.isEnabled()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || !player.isUsingItem() || !player.onGround()) {
			return;
		}
		if (player.input == null || !player.input.keyPresses.forward()) {
			return;
		}
		player.jumpFromGround();
	}
}
