package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import org.lwjgl.glfw.GLFW;

/**
 * The sprint slowdown itself is applied from {@code PlayerEntityMixin} while this module is enabled.
 */
public class KeepSprint extends Module {
	private final NumberSetting keepPercent = new NumberSetting("Keep Percent", this, 100.0, 0.0, 100.0, 5.0);
	private final BooleanSetting restoreSprint = new BooleanSetting("Restore Sprint", this, true);

	public KeepSprint() {
		super("KeepSprint", Category.MOVEMENT, GLFW.GLFW_KEY_K);
		setDescription("Maintains full sprint momentum when hitting targets.");
		addSetting(keepPercent);
		addSetting(restoreSprint);
	}

	public double kept() {
		return keepPercent.getValue() / 100.0;
	}

	public boolean restoresSprint() {
		return restoreSprint.isEnabled();
	}
}
