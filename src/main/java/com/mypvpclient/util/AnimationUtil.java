package com.mypvpclient.util;

public final class AnimationUtil {
	private AnimationUtil() {
	}

	public static float lerp(float current, float target, float deltaSeconds, float speed) {
		float step = deltaSeconds * speed;
		if (step < 0.0f) {
			step = 0.0f;
		}
		return current + (target - current) * Math.min(1.0f, step);
	}

	public static int lerpColor(int colorA, int colorB, float progress) {
		float t = progress;
		if (t < 0.0f) {
			t = 0.0f;
		} else if (t > 1.0f) {
			t = 1.0f;
		}
		int a = blend((colorA >>> 24) & 0xFF, (colorB >>> 24) & 0xFF, t);
		int r = blend((colorA >>> 16) & 0xFF, (colorB >>> 16) & 0xFF, t);
		int g = blend((colorA >>> 8) & 0xFF, (colorB >>> 8) & 0xFF, t);
		int b = blend(colorA & 0xFF, colorB & 0xFF, t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static int blend(int from, int to, float progress) {
		return Math.round(from + (to - from) * progress);
	}
}
