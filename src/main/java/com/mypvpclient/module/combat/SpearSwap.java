package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/**
 * Pulls the best spear when someone is in front. A falling mace swap still wins,
 * because MaceSwap runs at the start of the tick and this runs at the end.
 */
public class SpearSwap extends Module {
	private final NumberSetting range = new NumberSetting("Range", this, 5.0, 2.5, 6.0, 0.5);
	private final BooleanSetting swapBack = new BooleanSetting("Swap Back", this, true);

	private int returnSlot = -1;

	public SpearSwap() {
		super("SpearSwap", Category.COMBAT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Swaps to your best spear when a target is in front, then swaps back.");
		addSetting(range);
		addSetting(swapBack);
	}

	@Override
	public void onDisable() {
		restore(Minecraft.getInstance());
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gui.screen() != null) {
			restore(mc);
			return;
		}
		if (player.isUsingItem() && !SpearItems.isSpear(player.getUseItem())) {
			return;
		}
		Inventory inventory = player.getInventory();
		if (leaveMaceFall(player, inventory)) {
			return;
		}
		if (SpearItems.alongLook(player, range.getValue()) == null) {
			if (swapBack.isEnabled()) {
				restore(mc);
			}
			return;
		}
		int spear = SpearItems.findBestHotbar(inventory);
		int selected = inventory.getSelectedSlot();
		if (spear < 0 || spear == selected) {
			return;
		}
		if (swapBack.isEnabled() && returnSlot < 0) {
			returnSlot = selected;
		}
		SpearItems.select(player, spear);
	}

	private void restore(Minecraft mc) {
		if (returnSlot < 0) {
			return;
		}
		if (mc.player != null) {
			SpearItems.select(mc.player, returnSlot);
		}
		returnSlot = -1;
	}

	private static boolean leaveMaceFall(LocalPlayer player, Inventory inventory) {
		MaceSwap maceSwap = ModuleManager.getModule(MaceSwap.class);
		return maceSwap != null
			&& maceSwap.isEnabled()
			&& player.fallDistance > 1.5
			&& SpearItems.hotbarHas(inventory, Items.MACE);
	}
}
