package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.FriendManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class ShieldBreaker extends Module {
	private final NumberSetting holdTicks = new NumberSetting("Hold Ticks", this, 1.0, 1.0, 5.0, 1.0);
	private int previousSlot = -1;
	private int restoreIn;

	public ShieldBreaker() {
		super("ShieldBreaker", Category.COMBAT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Swaps to an Axe to disable an enemy's raised shield, then swaps back.");
		addSetting(holdTicks);
	}

	public static void onAttack(LocalPlayer player, Entity target) {
		ShieldBreaker module = ModuleManager.getModule(ShieldBreaker.class);
		if (module != null && module.isEnabled()) {
			module.breakShield(player, target);
		}
	}

	@Override
	public void onDisable() {
		restoreNow();
	}

	@Override
	public void onTick() {
		if (restoreIn <= 0) {
			return;
		}
		restoreIn--;
		if (restoreIn == 0) {
			restoreNow();
		}
	}

	private void breakShield(LocalPlayer player, Entity target) {
		if (!(target instanceof Player blocking) || !blocking.isBlocking() || blocking == player) {
			return;
		}
		if (FriendManager.isFriend(blocking.getName().getString())) {
			return;
		}
		Inventory inventory = player.getInventory();
		if (isAxe(inventory.getSelectedItem())) {
			return;
		}
		int axe = findAxe(inventory);
		if (axe < 0) {
			return;
		}
		previousSlot = inventory.getSelectedSlot();
		inventory.setSelectedSlot(axe);
		restoreIn = (int) holdTicks.getValue();
	}

	private void restoreNow() {
		restoreIn = 0;
		if (previousSlot < 0) {
			return;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			player.getInventory().setSelectedSlot(previousSlot);
		}
		previousSlot = -1;
	}

	private static boolean isAxe(ItemStack stack) {
		return stack.typeHolder().is(ItemTags.AXES);
	}

	private static int findAxe(Inventory inventory) {
		for (int slot = 0; slot < 9; slot++) {
			if (isAxe(inventory.getItem(slot))) {
				return slot;
			}
		}
		return -1;
	}
}
