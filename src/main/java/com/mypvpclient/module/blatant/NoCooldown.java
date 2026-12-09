package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import org.lwjgl.glfw.GLFW;

public class NoCooldown extends Module {
	private final BooleanSetting itemCooldowns = new BooleanSetting("Item Cooldowns", this, true);
	private final BooleanSetting attackCooldown = new BooleanSetting("Attack Cooldown", this, true);

	public NoCooldown() {
		super("NoCooldown", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Removes client-side item cooldowns (Pearls, Wind Charges, Shields) and weapon swing delay.");
		addSetting(itemCooldowns);
		addSetting(attackCooldown);
	}

	public static boolean isItemCooldownBypassActive() {
		NoCooldown module = ModuleManager.getModule(NoCooldown.class);
		return module != null && module.isEnabled() && module.itemCooldowns.isEnabled();
	}

	public static boolean isAttackCooldownBypassActive() {
		NoCooldown module = ModuleManager.getModule(NoCooldown.class);
		return module != null && module.isEnabled() && module.attackCooldown.isEnabled();
	}
}
