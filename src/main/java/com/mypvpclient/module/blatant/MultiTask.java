package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import org.lwjgl.glfw.GLFW;

public class MultiTask extends Module {
	private final BooleanSetting eatAndAttack = new BooleanSetting("Eat & Attack", this, true);
	private final BooleanSetting mineAndUse = new BooleanSetting("Mine & Use", this, true);

	public MultiTask() {
		super("MultiTask", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Allows attacking, mining, and placing blocks/crystals while eating or using items.");
		addSetting(eatAndAttack);
		addSetting(mineAndUse);
	}

	public static boolean isActive() {
		MultiTask module = ModuleManager.getModule(MultiTask.class);
		return module != null && module.isEnabled();
	}

	/** Left-click attacks keep running while an item is being used. */
	public static boolean allowAttackWhileUsing() {
		MultiTask module = ModuleManager.getModule(MultiTask.class);
		return module != null && module.isEnabled() && module.eatAndAttack.isEnabled();
	}

	/** Held mining keeps running while an item is being used. */
	public static boolean allowMineWhileUsing() {
		MultiTask module = ModuleManager.getModule(MultiTask.class);
		return module != null && module.isEnabled() && module.mineAndUse.isEnabled();
	}
}
