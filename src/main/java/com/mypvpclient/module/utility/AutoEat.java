package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class AutoEat extends Module {
	private final NumberSetting hungerThreshold = new NumberSetting("Hunger Threshold", this, 14.0, 6.0, 19.0, 1.0);
	private int previousSlot = -1;
	private boolean eating;

	public AutoEat() {
		super("AutoEat", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically eats food when hunger drops below threshold.");
		addSetting(hungerThreshold);
	}

	@Override
	public void onDisable() {
		stop(Minecraft.getInstance());
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.options == null) {
			return;
		}
		if (mc.gui.screen() != null) {
			if (eating) {
				stop(mc);
			}
			return;
		}

		int hunger = mc.player.getFoodData().getFoodLevel();
		if (eating) {
			if (hunger >= 20) {
				stop(mc);
				return;
			}
			Inventory inventory = mc.player.getInventory();
			if (!isFood(inventory.getSelectedItem())) {
				int food = findFood(inventory);
				if (food < 0) {
					stop(mc);
					return;
				}
				inventory.setSelectedSlot(food);
			}
			mc.options.keyUse.setDown(true);
			return;
		}

		if (hunger > hungerThreshold.getValue()) {
			return;
		}
		Inventory inventory = mc.player.getInventory();
		int food = findFood(inventory);
		if (food < 0) {
			return;
		}
		previousSlot = inventory.getSelectedSlot();
		inventory.setSelectedSlot(food);
		mc.options.keyUse.setDown(true);
		eating = true;
	}

	private void stop(Minecraft mc) {
		if (mc.options != null) {
			mc.options.keyUse.setDown(false);
		}
		if (eating && previousSlot >= 0 && mc.player != null) {
			mc.player.getInventory().setSelectedSlot(previousSlot);
		}
		previousSlot = -1;
		eating = false;
	}

	private static int findFood(Inventory inventory) {
		for (int slot = 0; slot < 9; slot++) {
			if (isFood(inventory.getItem(slot))) {
				return slot;
			}
		}
		return -1;
	}

	private static boolean isFood(ItemStack stack) {
		return stack.has(DataComponents.FOOD);
	}
}
