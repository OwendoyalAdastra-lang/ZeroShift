package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.lwjgl.glfw.GLFW;

/**
 * 26.2 dropped ArmorItem and ClickType. Defense is the armor attribute, and
 * shift-click is {@code handleContainerInput} with {@link ContainerInput#QUICK_MOVE}.
 * An occupied slot is shift-clicked out first; the better piece moves in on a later tick.
 */
public class AutoArmor extends Module {
	private final NumberSetting delay = new NumberSetting("Delay", this, 150.0, 0.0, 500.0, 10.0);
	private long lastClickNanos;

	public AutoArmor() {
		super("AutoArmor", Category.UTILITY, GLFW.GLFW_KEY_U);
		setDescription("Automatically equips the strongest armor in your inventory.");
		addSetting(delay);
	}

	@Override
	public void onDisable() {
		lastClickNanos = 0L;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gameMode == null || mc.gui.screen() != null) {
			return;
		}
		if (delay.getValue() <= 0.0) {
			for (int attempt = 0; attempt < 4 && equipOnce(mc); attempt++) {
				// One tick can fill every empty armor slot when Delay is 0.
			}
			return;
		}
		long waitNanos = (long) (delay.getValue() * 1_000_000.0);
		if (System.nanoTime() - lastClickNanos < waitNanos) {
			return;
		}
		if (equipOnce(mc)) {
			lastClickNanos = System.nanoTime();
		}
	}

	private boolean equipOnce(Minecraft mc) {
		if (mc.player.containerMenu != mc.player.inventoryMenu || mc.player.hasInfiniteMaterials()) {
			return false;
		}
		if (!mc.player.containerMenu.getCarried().isEmpty()) {
			return false;
		}

		Inventory inventory = mc.player.getInventory();
		int bestInventorySlot = -1;
		EquipmentSlot bestSlot = null;
		double bestDefense = 0.0;
		for (int slot = 0; slot < 36; slot++) {
			ItemStack stack = inventory.getItem(slot);
			EquipmentSlot equipmentSlot = armorSlot(mc.player.getEquipmentSlotForItem(stack));
			if (equipmentSlot == null) {
				continue;
			}
			double defense = armorPoints(stack, equipmentSlot);
			double worn = armorPoints(mc.player.getItemBySlot(equipmentSlot), equipmentSlot);
			if (defense <= worn || defense <= bestDefense) {
				continue;
			}
			bestInventorySlot = slot;
			bestSlot = equipmentSlot;
			bestDefense = defense;
		}
		if (bestInventorySlot < 0 || bestSlot == null) {
			return false;
		}

		int containerId = mc.player.inventoryMenu.containerId;
		ItemStack worn = mc.player.getItemBySlot(bestSlot);
		int clickSlot = worn.isEmpty() ? menuSlot(bestInventorySlot) : armorMenuSlot(bestSlot);
		mc.gameMode.handleContainerInput(containerId, clickSlot, 0, ContainerInput.QUICK_MOVE, mc.player);
		return true;
	}

	private static EquipmentSlot armorSlot(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD, CHEST, LEGS, FEET -> slot;
			default -> null;
		};
	}

	private static int armorMenuSlot(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> InventoryMenu.ARMOR_SLOT_START;
			case CHEST -> InventoryMenu.ARMOR_SLOT_START + 1;
			case LEGS -> InventoryMenu.ARMOR_SLOT_START + 2;
			case FEET -> InventoryMenu.ARMOR_SLOT_START + 3;
			default -> -1;
		};
	}

	private static int menuSlot(int inventorySlot) {
		if (inventorySlot < 9) {
			return InventoryMenu.USE_ROW_SLOT_START + inventorySlot;
		}
		return inventorySlot;
	}

	private static double armorPoints(ItemStack stack, EquipmentSlot slot) {
		if (stack.isEmpty()) {
			return 0.0;
		}
		ItemAttributeModifiers modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
		if (modifiers == null) {
			return 0.0;
		}
		return modifiers.compute(Attributes.ARMOR, 0.0, slot);
	}
}
