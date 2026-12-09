package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.ArmSwing;
import com.mypvpclient.util.RotationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

public class AntiAim extends Module {
	private final BooleanSetting jitterMode = new BooleanSetting("Jitter Mode", this, true);
	private final NumberSetting spinSpeed = new NumberSetting("Spin Speed", this, 45.0, 10.0, 90.0, 5.0);
	private final NumberSetting downPitch = new NumberSetting("Down Pitch", this, 89.0, 0.0, 90.0, 5.0);
	private float serverYaw;
	private boolean jitterPositive = true;

	public AntiAim() {
		super("AntiAim", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Rapidly spins or jitters server-side yaw/pitch while keeping your camera steady.");
		addSetting(jitterMode);
		addSetting(spinSpeed);
		addSetting(downPitch);
	}

	@Override
	public void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			serverYaw = mc.player.getYRot();
		}
		jitterPositive = true;
	}

	@Override
	public void onDisable() {
		RotationManager.clearRotation();
	}

	@Override
	public void onPreTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || ArmSwing.isSwinging(mc.player) || mc.options.keyAttack.isDown() || scaffoldPlacing(mc)) {
			return;
		}
		if (jitterMode.isEnabled()) {
			serverYaw = mc.player.getYRot() + (jitterPositive ? 115.0f : -115.0f);
			jitterPositive = !jitterPositive;
		} else {
			serverYaw += (float) spinSpeed.getValue();
		}
		serverYaw = Mth.wrapDegrees(serverYaw);
		RotationManager.setSilentRotation(serverYaw, (float) downPitch.getValue());
	}

	private static boolean scaffoldPlacing(Minecraft mc) {
		for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
			Module module = ModuleManager.MODULES.get(i);
			if (module.isEnabled() && "Scaffold".equals(module.getName())) {
				return mc.options.keyUse.isDown();
			}
		}
		return false;
	}
}
