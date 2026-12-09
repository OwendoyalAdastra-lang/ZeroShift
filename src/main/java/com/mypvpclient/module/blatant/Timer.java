package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import org.lwjgl.glfw.GLFW;

/**
 * {@code TimerMixin} divides {@code Minecraft.getTickTargetMillis} by this speed.
 * Disabling the module stops the change, which puts the client tick rate back at 1.0.
 */
public class Timer extends Module {
	private final NumberSetting speed = new NumberSetting("Speed", this, 1.25, 0.5, 10.0, 0.25);

	public Timer() {
		super("Timer", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Scales client game tick speed for faster movement and actions.");
		addSetting(speed);
	}

	public float speed() {
		return (float) speed.getValue();
	}
}
