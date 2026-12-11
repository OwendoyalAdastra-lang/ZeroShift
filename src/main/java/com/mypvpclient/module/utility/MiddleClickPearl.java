package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.ClientKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

public class MiddleClickPearl extends Module {
	private final NumberSetting cooldownTicks = new NumberSetting("Cooldown Ticks", this, 0.0, 0.0, 40.0, 1.0);
	private boolean wasMiddle;
	private int restoreSlot = -1;
	private int cool;

	public MiddleClickPearl() {
		super("MiddleClickPearl", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Throws an Ender Pearl from your hotbar on middle-click.");
		addSetting(cooldownTicks);
	}

	@Override
	public void onDisable() {
		wasMiddle = false;
		cool = 0;
		restore(Minecraft.getInstance());
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gameMode == null || mc.getWindow() == null) {
			return;
		}

		boolean down = ClientKeys.isMiddleDown();
		boolean pressed = down && !wasMiddle;
		wasMiddle = down;
		boolean cooling = cool > 0;
		if (cool > 0) {
			cool--;
		}
		if (restoreSlot >= 0) {
			restore(mc);
		}
		if (!pressed || cooling || mc.gui.screen() != null || mc.player.isUsingItem()) {
			return;
		}

		Inventory inventory = mc.player.getInventory();
		int pearl = findPearl(inventory);
		if (pearl < 0) {
			return;
		}
		int selected = inventory.getSelectedSlot();
		if (pearl != selected) {
			inventory.setSelectedSlot(pearl);
			restoreSlot = selected;
		}
		mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
		cool = (int) cooldownTicks.getValue();
	}

	private void restore(Minecraft mc) {
		if (restoreSlot < 0) {
			return;
		}
		if (mc.player != null) {
			mc.player.getInventory().setSelectedSlot(restoreSlot);
		}
		restoreSlot = -1;
	}

	private static int findPearl(Inventory inventory) {
		for (int slot = 0; slot < 9; slot++) {
			if (inventory.getItem(slot).is(Items.ENDER_PEARL)) {
				return slot;
			}
		}
		return -1;
	}
}
