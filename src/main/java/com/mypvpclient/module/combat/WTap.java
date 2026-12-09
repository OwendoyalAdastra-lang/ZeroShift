package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

public class WTap extends Module {
	private final NumberSetting delayTicks = new NumberSetting("Delay Ticks", this, 1.0, 1.0, 4.0, 1.0);
	private int pauseTicks;
	private boolean resume;

	public WTap() {
		super("WTap", Category.COMBAT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Briefly resets sprint on hit to maximize knockback safely.");
		addSetting(delayTicks);
	}

	public static void onAttack(LocalPlayer player, Entity target) {
		WTap module = ModuleManager.getModule(WTap.class);
		if (module != null && module.isEnabled()) {
			module.mark(player, target);
		}
	}

	@Override
	public void onDisable() {
		if (resume || pauseTicks > 0) {
			LocalPlayer player = Minecraft.getInstance().player;
			if (player != null) {
				player.setSprinting(true);
			}
		}
		pauseTicks = 0;
		resume = false;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		if (pauseTicks > 0) {
			mc.player.setSprinting(false);
			pauseTicks--;
			if (pauseTicks == 0) {
				resume = true;
			}
			return;
		}
		if (resume) {
			mc.player.setSprinting(true);
			resume = false;
		}
	}

	private void mark(LocalPlayer player, Entity target) {
		if (!(target instanceof LivingEntity) || !player.isSprinting()) {
			return;
		}
		pauseTicks = Math.max(pauseTicks, (int) delayTicks.getValue());
	}
}
