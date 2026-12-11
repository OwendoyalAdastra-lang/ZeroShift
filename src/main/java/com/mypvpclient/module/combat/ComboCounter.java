package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

public class ComboCounter extends Module {
	private final BooleanSetting resetOnHurt = new BooleanSetting("Reset On Hurt", this, true);
	private static int combo;

	public ComboCounter() {
		super("ComboCounter", Category.COMBAT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Tracks your current melee hit streak in combat.");
		addSetting(resetOnHurt);
	}

	public static int getCombo() {
		return combo;
	}

	public static void onAttack(LocalPlayer player, Entity target) {
		ComboCounter module = ModuleManager.getModule(ComboCounter.class);
		if (module == null || !module.isEnabled() || (module.resetOnHurt.isEnabled() && player.hurtTime > 0)) {
			return;
		}
		if (target instanceof LivingEntity living && living != player && !living.isDeadOrDying()) {
			combo++;
		}
	}

	@Override
	public void onDisable() {
		combo = 0;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (resetOnHurt.isEnabled() && mc.player != null && mc.player.hurtTime > 0) {
			combo = 0;
		}
	}
}
