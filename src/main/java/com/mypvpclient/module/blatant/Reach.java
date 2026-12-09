package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import org.lwjgl.glfw.GLFW;

/** {@code ReachMixin} returns this distance from {@code Player.entityInteractionRange}. */
public class Reach extends Module {
	private final NumberSetting distance = new NumberSetting("Distance", this, 4.2, 3.0, 6.5, 0.1);

	public Reach() {
		super("Reach", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Extends entity interaction reach beyond vanilla 3.0 blocks.");
		addSetting(distance);
	}

	public double distance() {
		return distance.getValue();
	}
}
