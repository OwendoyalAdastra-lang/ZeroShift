package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import org.lwjgl.glfw.GLFW;

public class FastEat extends Module {
	private final BooleanSetting swapBack = new BooleanSetting("Swap Back", this, true);
	private final BooleanSetting packetBurst = new BooleanSetting("Packet Burst", this, false);
	private final NumberSetting burstPackets = new NumberSetting("Burst Packets", this, 20.0, 5.0, 32.0, 1.0);

	private int weaponSlot = -1;
	private boolean acted;

	public FastEat() {
		super("FastEat", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Finishes eating at the exact tick and swaps back to your weapon.");
		addSetting(swapBack);
		addSetting(packetBurst);
		addSetting(burstPackets);
	}

	@Override
	public void onDisable() {
		weaponSlot = -1;
		acted = false;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null) {
			acted = false;
			return;
		}

		boolean using = player.isUsingItem() && isConsumable(player.getUseItem());
		if (!using) {
			ItemStack held = player.getInventory().getSelectedItem();
			if (!isConsumable(held)) {
				weaponSlot = player.getInventory().getSelectedSlot();
			}
			acted = false;
			return;
		}
		if (acted) {
			return;
		}

		if (packetBurst.isEnabled()) {
			if (player.getTicksUsingItem() < 4 || player.connection == null) {
				return;
			}
			int count = (int) burstPackets.getValue();
			boolean onGround = player.onGround();
			boolean horizontalCollision = player.horizontalCollision;
			for (int i = 0; i < count; i++) {
				player.connection.send(new ServerboundMovePlayerPacket.StatusOnly(onGround, horizontalCollision));
			}
			acted = true;
			return;
		}

		if (player.getTicksUsingItem() < 32) {
			return;
		}
		mc.gameMode.releaseUsingItem(player);
		if (swapBack.isEnabled()) {
			restore(player);
		}
		acted = true;
	}

	private void restore(LocalPlayer player) {
		if (weaponSlot < 0) {
			return;
		}
		Inventory inventory = player.getInventory();
		inventory.setSelectedSlot(weaponSlot);
	}

	private static boolean isConsumable(ItemStack stack) {
		return stack.has(DataComponents.FOOD) || stack.getItem() instanceof PotionItem;
	}
}
