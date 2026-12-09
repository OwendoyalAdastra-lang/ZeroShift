package com.mypvpclient.module;

import com.mypvpclient.config.ClientEdition;
import com.mypvpclient.util.RotationManager;
import java.util.ArrayList;
import java.util.List;

public final class ModuleManager {
	public static final List<Module> MODULES = new ArrayList<>();

	private ModuleManager() {
	}

	public static void register(Module module) {
		MODULES.add(module);
	}

	/**
	 * Attack modules run here so their packets go out before {@code LocalPlayer.sendPosition()}.
	 * Silent rotations are held off until after those attacks, then {@code onPreTick} may set them.
	 */
	public static void onPreTick() {
		RotationManager.suppressSilent();
		for (int i = 0; i < MODULES.size(); i++) {
			Module module = MODULES.get(i);
			if (module.isEnabled() && ClientEdition.isModuleAllowed(module) && runsBeforeMovement(module)) {
				module.onTick();
			}
		}
		for (int i = 0; i < MODULES.size(); i++) {
			Module module = MODULES.get(i);
			if (module.isEnabled() && ClientEdition.isModuleAllowed(module)) {
				module.onPreTick();
			}
		}
	}

	public static void onTick() {
		for (int i = 0; i < MODULES.size(); i++) {
			Module module = MODULES.get(i);
			if (module.isEnabled() && ClientEdition.isModuleAllowed(module) && !runsBeforeMovement(module)) {
				module.onTick();
			}
		}
	}

	private static boolean runsBeforeMovement(Module module) {
		return switch (module.getName()) {
			case "TriggerBot", "KillAura", "CrystalAura", "AimAssist", "ShieldBreaker", "WTap", "Criticals", "JumpReset" -> true;
			default -> false;
		};
	}

	public static List<Module> getModulesByCategory(Module.Category category) {
		List<Module> matches = new ArrayList<>();
		for (int i = 0; i < MODULES.size(); i++) {
			Module module = MODULES.get(i);
			if (module.getCategory() == category) {
				matches.add(module);
			}
		}
		return matches;
	}

	public static <T extends Module> T getModule(Class<T> type) {
		for (int i = 0; i < MODULES.size(); i++) {
			Module module = MODULES.get(i);
			if (type.isInstance(module)) {
				return type.cast(module);
			}
		}
		return null;
	}
}
