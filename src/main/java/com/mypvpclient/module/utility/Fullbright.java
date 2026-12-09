package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import org.lwjgl.glfw.GLFW;

/**
 * Gamma's slider rejects anything outside 0–1, so 16.0 is written past that check.
 * The previous value is put back on disable, and options are not saved while boosted.
 */
public class Fullbright extends Module {
	private static final double BOOSTED = 16.0;

	private static Field valueField;
	private double previous = 0.5;
	private boolean applied;

	public Fullbright() {
		super("Fullbright", Category.UTILITY, GLFW.GLFW_KEY_B);
		setDescription("Boosts gamma to see clearly in dark caves and arenas.");
	}

	@Override
	public void onEnable() {
		OptionInstance<Double> gamma = Minecraft.getInstance().options.gamma();
		previous = gamma.get();
		writeGamma(gamma, BOOSTED);
		applied = true;
	}

	@Override
	public void onDisable() {
		if (!applied) {
			return;
		}
		writeGamma(Minecraft.getInstance().options.gamma(), previous);
		applied = false;
	}

	@Override
	public void onTick() {
		if (!applied) {
			return;
		}
		OptionInstance<Double> gamma = Minecraft.getInstance().options.gamma();
		if (gamma.get() != BOOSTED) {
			writeGamma(gamma, BOOSTED);
		}
	}

	private static void writeGamma(OptionInstance<Double> gamma, double value) {
		if (value >= 0.0 && value <= 1.0) {
			gamma.set(value);
			return;
		}
		try {
			if (valueField == null) {
				valueField = OptionInstance.class.getDeclaredField("value");
				valueField.setAccessible(true);
			}
			valueField.set(gamma, value);
		} catch (ReflectiveOperationException exception) {
			gamma.set(1.0);
		}
	}
}
