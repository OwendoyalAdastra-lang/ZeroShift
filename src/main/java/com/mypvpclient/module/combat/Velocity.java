package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import org.lwjgl.glfw.GLFW;

public class Velocity extends Module {
	private final NumberSetting horizontal = new NumberSetting("Horizontal", this, 0.90, 0.0, 1.0, 0.05);
	private final NumberSetting vertical = new NumberSetting("Vertical", this, 1.0, 0.0, 1.0, 0.05);

	public Velocity() {
		super("Velocity", Category.COMBAT, GLFW.GLFW_KEY_V);
		setDescription("Scales or cancels incoming knockback velocity.");
		addSetting(horizontal);
		addSetting(vertical);
	}

	public double getHorizontal() {
		return horizontal.getValue();
	}

	public void setHorizontal(double horizontal) {
		this.horizontal.setValue(horizontal);
	}

	public double getVertical() {
		return vertical.getValue();
	}

	public void setVertical(double vertical) {
		this.vertical.setValue(vertical);
	}
}
