package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class AutoFirework extends Module {
	private final NumberSetting minSpeed = new NumberSetting("Min Speed", this, 1.2, 0.5, 2.5, 0.1);
	private final NumberSetting cooldownTicks = new NumberSetting("Cooldown Ticks", this, 30.0, 10.0, 80.0, 5.0);
	private int cooldown;

	public AutoFirework() {
		super("AutoFirework", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically boosts with Firework Rockets when Elytra speed drops.");
		addSetting(minSpeed);
		addSetting(cooldownTicks);
	}

	@Override
	public void onEnable() {
		cooldown = 0;
	}

	@Override
	public void onTick() {
		if (cooldown > 0) {
			cooldown--;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gameMode == null || mc.gui.screen() != null || cooldown > 0) {
			return;
		}
		if (!mc.player.isFallFlying()) {
			return;
		}
		Vec3 velocity = mc.player.getDeltaMovement();
		if (Math.hypot(velocity.x, velocity.z) >= minSpeed.getValue()) {
			return;
		}
		Inventory inventory = mc.player.getInventory();
		int rocket = -1;
		for (int slot = 0; slot < 9; slot++) {
			if (inventory.getItem(slot).is(Items.FIREWORK_ROCKET)) {
				rocket = slot;
				break;
			}
		}
		if (rocket < 0) {
			return;
		}
		int previous = inventory.getSelectedSlot();
		if (rocket != previous) {
			inventory.setSelectedSlot(rocket);
		}
		mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
		if (rocket != previous) {
			inventory.setSelectedSlot(previous);
		}
		cooldown = (int) cooldownTicks.getValue();
	}
}
