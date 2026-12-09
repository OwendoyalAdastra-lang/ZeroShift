package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/**
 * 26.2 replaced handleInventoryMouseClick with handleContainerInput.
 * Offhand is menu slot {@link InventoryMenu#SHIELD_SLOT} (45).
 */
public class AutoTotem extends Module {
	private final NumberSetting healthThreshold = new NumberSetting("Health Threshold", this, 20.0, 4.0, 20.0, 1.0);
	private final NumberSetting delayTicks = new NumberSetting("Delay Ticks", this, 1.0, 0.0, 5.0, 1.0);

	private int cooldown;
	private int stage;
	private int fromMenuSlot = -1;

	public AutoTotem() {
		super("AutoTotem", Category.UTILITY, GLFW.GLFW_KEY_T);
		setDescription("Automatically moves Totems of Undying into your offhand.");
		addSetting(healthThreshold);
		addSetting(delayTicks);
	}

	public static boolean isRefilling() {
		AutoTotem module = ModuleManager.getModule(AutoTotem.class);
		return module != null && module.isEnabled() && module.stage != 0;
	}

	@Override
	public void onDisable() {
		cooldown = 0;
		stage = 0;
		fromMenuSlot = -1;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gameMode == null) {
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (mc.gui.screen() instanceof AbstractContainerScreen || mc.player.containerMenu != mc.player.inventoryMenu) {
			return;
		}
		if (mc.player.hasInfiniteMaterials()) {
			return;
		}

		int containerId = mc.player.inventoryMenu.containerId;
		ItemStack carried = mc.player.containerMenu.getCarried();
		if (stage == 1) {
			click(mc, containerId, InventoryMenu.SHIELD_SLOT);
			stage = mc.player.containerMenu.getCarried().isEmpty() ? 0 : 2;
			cooldown = delay();
			return;
		}
		if (stage == 2) {
			if (fromMenuSlot >= 0) {
				click(mc, containerId, fromMenuSlot);
			}
			stage = 0;
			fromMenuSlot = -1;
			cooldown = delay();
			return;
		}
		if (mc.player.getHealth() > healthThreshold.getValue()) {
			return;
		}
		if (!carried.isEmpty() || mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
			return;
		}

		int inventorySlot = findTotem(mc.player.getInventory());
		if (inventorySlot < 0) {
			return;
		}
		fromMenuSlot = inventorySlot < 9 ? 36 + inventorySlot : inventorySlot;
		click(mc, containerId, fromMenuSlot);
		stage = 1;
		cooldown = delay();
	}

	private int delay() {
		return (int) Math.round(delayTicks.getValue());
	}

	private static void click(Minecraft mc, int containerId, int slot) {
		mc.gameMode.handleContainerInput(containerId, slot, 0, ContainerInput.PICKUP, mc.player);
	}

	private static int findTotem(Inventory inventory) {
		for (int slot = 0; slot < 36; slot++) {
			if (inventory.getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
				return slot;
			}
		}
		return -1;
	}
}
