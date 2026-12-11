package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.util.RotationManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class Panic extends Module {
	private final BooleanSetting keepRender = new BooleanSetting("Keep Render", this, false);
	private final List<Module> saved = new ArrayList<>();

	public Panic() {
		super("Panic", Category.UTILITY, GLFW.GLFW_KEY_DELETE);
		setDescription("Instantly disables all active modules and hides the HUD.");
		addSetting(keepRender);
	}

	@Override
	public void onEnable() {
		if (Minecraft.getInstance().player == null) {
			setEnabled(false);
			return;
		}
		saved.clear();
		List<Module> snapshot = new ArrayList<>(ModuleManager.MODULES);
		for (int i = 0; i < snapshot.size(); i++) {
			Module module = snapshot.get(i);
			if (module == this || !module.isEnabled()) {
				continue;
			}
			if (keepRender.isEnabled() && module.getCategory() == Category.RENDER) {
				continue;
			}
			saved.add(module);
		}
		for (int i = 0; i < saved.size(); i++) {
			saved.get(i).setEnabled(false);
		}
		RotationManager.clear();
	}

	@Override
	public void onDisable() {
		for (int i = 0; i < saved.size(); i++) {
			saved.get(i).setEnabled(true);
		}
		saved.clear();
	}
}
