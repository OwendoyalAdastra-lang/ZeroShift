package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class JumpReset extends Module {
	private final NumberSetting chance = new NumberSetting("Chance", this, 85.0, 20.0, 100.0, 5.0);

	public JumpReset() {
		super("JumpReset", Category.COMBAT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Triggers a legit timed jump on knockback impact to reduce KB naturally.");
		addSetting(chance);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		// The impact tick decremented hurtTime to 9. This runs on the next START, before sendPosition.
		if (!mc.player.onGround() || mc.player.hurtTime != 9) {
			return;
		}
		if (mc.player.isShiftKeyDown() || mc.player.isInWater() || mc.player.isInLava()) {
			return;
		}
		if (mc.player.getRandom().nextDouble() > chance.getValue() / 100.0) {
			return;
		}
		mc.player.jumpFromGround();
	}
}
