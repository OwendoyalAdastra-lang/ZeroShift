package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.lwjgl.glfw.GLFW;

/**
 * 26.2 has no {@code handleInventoryMouseClick}. A chest swap is three
 * {@code handleContainerInput} pickups: take the item, exchange it with menu
 * slot 6, then put the old chest piece back. Slots 9–44 are the storage and hotbar.
 */
public class ElytraSwap extends Module {
	private static final int CHEST_MENU_SLOT = InventoryMenu.ARMOR_SLOT_START + 1;
	private static final int MENU_FIRST = 9;
	private static final int MENU_LAST = 44;
	private static final double DEPLOY_FALL = 1.5;

	private final BooleanSetting autoArmorOnLand = new BooleanSetting("Auto Armor On Land", this, true);
	private final BooleanSetting autoDeployInAir = new BooleanSetting("Auto Deploy In Air", this, true);
	private boolean wasAirborne;

	public ElytraSwap() {
		super("ElytraSwap", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Instantly swaps between your Chestplate and Elytra, auto-re-equipping armor on landing.");
		addSetting(autoArmorOnLand);
		addSetting(autoDeployInAir);
	}

	@Override
	public void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player != null) {
			boolean wearingElytra = player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
			swapChest(mc, findSwap(mc, !wearingElytra));
			wasAirborne = !player.onGround();
		}
		if (!autoArmorOnLand.isEnabled()) {
			setEnabled(false);
		}
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null) {
			return;
		}
		boolean wearingElytra = player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
		boolean airborne = !player.onGround() || player.isFallFlying();
		if (autoDeployInAir.isEnabled()
				&& mc.options.keyJump.isDown()
				&& !player.onGround()
				&& player.fallDistance > DEPLOY_FALL
				&& !wearingElytra) {
			swapChest(mc, findSwap(mc, true));
		} else if (autoArmorOnLand.isEnabled() && wearingElytra && player.onGround() && wasAirborne) {
			swapChest(mc, findSwap(mc, false));
		}
		wasAirborne = airborne;
	}

	private static int findSwap(Minecraft mc, boolean elytra) {
		Inventory inventory = mc.player.getInventory();
		int bestMenu = -1;
		double bestArmor = -1.0;
		for (int menuSlot = MENU_FIRST; menuSlot <= MENU_LAST; menuSlot++) {
			int index = menuSlot >= InventoryMenu.USE_ROW_SLOT_START ? menuSlot - InventoryMenu.USE_ROW_SLOT_START : menuSlot;
			ItemStack stack = inventory.getItem(index);
			if (elytra) {
				if (stack.is(Items.ELYTRA)) {
					return menuSlot;
				}
				continue;
			}
			if (stack.isEmpty() || stack.is(Items.ELYTRA) || mc.player.getEquipmentSlotForItem(stack) != EquipmentSlot.CHEST) {
				continue;
			}
			double armor = armorPoints(stack);
			if (bestMenu < 0 || armor > bestArmor) {
				bestArmor = armor;
				bestMenu = menuSlot;
			}
		}
		return bestMenu;
	}

	private static boolean swapChest(Minecraft mc, int fromMenuSlot) {
		if (fromMenuSlot < 0 || mc.player == null || mc.gameMode == null) {
			return false;
		}
		if (mc.player.containerMenu != mc.player.inventoryMenu || !mc.player.containerMenu.getCarried().isEmpty()) {
			return false;
		}
		int containerId = mc.player.inventoryMenu.containerId;
		mc.gameMode.handleContainerInput(containerId, fromMenuSlot, 0, ContainerInput.PICKUP, mc.player);
		mc.gameMode.handleContainerInput(containerId, CHEST_MENU_SLOT, 0, ContainerInput.PICKUP, mc.player);
		mc.gameMode.handleContainerInput(containerId, fromMenuSlot, 0, ContainerInput.PICKUP, mc.player);
		return true;
	}

	private static double armorPoints(ItemStack stack) {
		ItemAttributeModifiers modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
		if (modifiers == null) {
			return 0.0;
		}
		return modifiers.compute(Attributes.ARMOR, 0.0, EquipmentSlot.CHEST);
	}
}
