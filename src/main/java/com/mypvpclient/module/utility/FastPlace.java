package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** {@code Minecraft.rightClickDelay} and {@code startUseItem} are private. The game is unobfuscated, so the names are stable. */
public class FastPlace extends Module {
	private static Field delayField;
	private static Method useItemMethod;
	private final NumberSetting placementsPerTick = new NumberSetting("Placements Per Tick", this, 1.0, 1.0, 10.0, 1.0);

	public FastPlace() {
		super("FastPlace", Category.UTILITY, GLFW.GLFW_KEY_F);
		setDescription("Removes the 4-tick delay and repeats the right-click place while it is held.");
		addSetting(placementsPerTick);
	}

	@Override
	public void onEnable() {
		setDelay(Minecraft.getInstance(), 0);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		setDelay(mc, 0);
		int placements = Math.max(1, (int) Math.round(placementsPerTick.getValue()));
		if (placements <= 1 || mc.player == null || mc.gameMode == null || mc.gui.screen() != null) {
			return;
		}
		if (!mc.options.keyUse.isDown() || mc.player.isUsingItem()) {
			return;
		}
		// handleKeybinds already placed once this tick because the delay was cleared.
		for (int i = 1; i < placements; i++) {
			startUseItem(mc);
		}
		setDelay(mc, 0);
	}

	private static void setDelay(Minecraft mc, int delay) {
		try {
			if (delayField == null) {
				delayField = Minecraft.class.getDeclaredField("rightClickDelay");
				delayField.setAccessible(true);
			}
			delayField.setInt(mc, delay);
		} catch (ReflectiveOperationException ignored) {
			// Leave the vanilla 4-tick delay in place if the field cannot be opened.
		}
	}

	private static void startUseItem(Minecraft mc) {
		try {
			if (useItemMethod == null) {
				useItemMethod = Minecraft.class.getDeclaredMethod("startUseItem");
				useItemMethod.setAccessible(true);
			}
			useItemMethod.invoke(mc);
		} catch (ReflectiveOperationException ignored) {
			// One placement this tick still comes from the held use key.
		}
	}
}
