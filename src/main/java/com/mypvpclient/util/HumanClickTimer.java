package com.mypvpclient.util;

import java.util.Random;

/**
 * Bell-curve delay between clicks. The sampled gap sits between the millisecond
 * delays for {@code minCps} and {@code maxCps}, then is clamped to 85%–115% of that range.
 */
public final class HumanClickTimer {
	private final Random random = new Random();
	private long nextClickAtMs;

	public boolean canClick(double minCps, double maxCps) {
		long now = System.currentTimeMillis();
		if (now < nextClickAtMs) {
			return false;
		}
		nextClickAtMs = now + sampleDelayMs(minCps, maxCps);
		return true;
	}

	private long sampleDelayMs(double minCps, double maxCps) {
		double lowCps = Math.max(0.1, Math.min(minCps, maxCps));
		double highCps = Math.max(lowCps, Math.max(minCps, maxCps));
		double slowMs = 1000.0 / lowCps;
		double fastMs = 1000.0 / highCps;
		double mean = (slowMs + fastMs) / 2.0;
		double spread = Math.max(1.0, (slowMs - fastMs) / 4.0);
		double delay = mean + random.nextGaussian() * spread;
		double clampLow = fastMs * 0.85;
		double clampHigh = slowMs * 1.15;
		delay = Math.max(clampLow, Math.min(clampHigh, delay));
		return Math.max(1L, Math.round(delay));
	}
}
