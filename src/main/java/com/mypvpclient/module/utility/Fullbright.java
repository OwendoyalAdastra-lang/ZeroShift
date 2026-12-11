package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import org.lwjgl.glfw.GLFW;

/**
 * Gamma's slider rejects anything outside 0–1, so 16.0 is written past that check.
 * The previous value is put back on disable, and options are not saved while boosted.
 */
public class Fullbright extends Module {
	private final NumberSetting gamma = new NumberSetting("Gamma", this, 16.0, 1.0, 16.0, 1.0);

	private static Field valueField;
	private double previous = 0.5;
	private boolean applied;

	public Fullbright() {
		super("Fullbright", Category.UTILITY, GLFW.GLFW_KEY_B);
		setDescription("Boosts gamma to see clearly in dark caves and arenas.");
		addSetting(gamma);
	}

	@Override
	public void onEnable() {
		OptionInstance<Double> option = Minecraft.getInstance().options.gamma();
		previous = option.get();
		writeGamma(option, gamma.getValue());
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
		OptionInstance<Double> option = Minecraft.getInstance().options.gamma();
		if (option.get() != gamma.getValue()) {
			writeGamma(option, gamma.getValue());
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
