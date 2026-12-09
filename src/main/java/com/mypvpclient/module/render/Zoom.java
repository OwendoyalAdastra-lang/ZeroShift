package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.AnimationUtil;
import org.lwjgl.glfw.GLFW;

public class Zoom extends Module {
	private static final float STEP_SECONDS = 0.008f;
	private static final float MAX_DELTA = 0.05f;
	private static float smoothed = -1.0f;
	private static long lastNanos;

	private final NumberSetting zoomFov = new NumberSetting("Zoom FOV", this, 25.0, 15.0, 50.0, 5.0);

	public Zoom() {
		super("Zoom", Category.RENDER, GLFW.GLFW_KEY_C);
		setDescription("Smoothly zooms your camera FOV in while enabled.");
		addSetting(zoomFov);
	}

	public static float apply(float vanilla) {
		Zoom zoom = ModuleManager.getModule(Zoom.class);
		boolean enabled = zoom != null && zoom.isEnabled();
		float target = enabled ? (float) zoom.zoomFov.getValue() : vanilla;
		long now = System.nanoTime();
		if (smoothed < 0.0f) {
			smoothed = vanilla;
			lastNanos = now;
		}
		float delta = (now - lastNanos) / 1_000_000_000.0f;
		if (delta < STEP_SECONDS) {
			return smoothed;
		}
		lastNanos = now;
		if (delta > 0.5f) {
			smoothed = target;
			return smoothed;
		}
		if (delta > MAX_DELTA) {
			delta = MAX_DELTA;
		}
		smoothed = AnimationUtil.lerp(smoothed, target, delta, 10.0f);
		if (!enabled && Math.abs(smoothed - vanilla) < 0.05f) {
			smoothed = vanilla;
		}
		return smoothed;
	}
}
