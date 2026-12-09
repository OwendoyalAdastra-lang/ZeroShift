package com.mypvpclient.util;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.setting.Setting;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;

/**
 * Classifies the server during the first two seconds of play and applies a matching module preset.
 * 26.2 has no {@code Minecraft.isSingleplayer()}; the integrated-server check is {@code hasSingleplayerServer()}.
 */
public final class AntiCheatDetector {
	public enum AntiCheatProfile {
		STRICT_SIMULATION,
		STANDARD_CHECK,
		VANILLA
	}

	private static final int SAMPLE_TICKS = 40;
	private static final int STRICT_PING_COUNT = 15;
	private static final long STRICT_WINDOW_NANOS = 2_000_000_000L;

	private static boolean autoAdapt = true;
	/**
	 * When false (Blatant Lock ON), STRICT and STANDARD turn {@code Category.BLATANT} modules off.
	 * When true (Blatant Lock OFF), those modules stay available on every backend server.
	 */
	public static boolean allowBlatantOverride = false;
	private static AntiCheatProfile profile = AntiCheatProfile.VANILLA;
	private static boolean sampling;
	private static boolean decided;
	private static int ticks;
	private static int pings;
	private static long windowStartNanos;
	/** Names this detector turned off, so a vanilla backend can turn those same modules back on. */
	private static final Set<String> forcedOff = new LinkedHashSet<>();

	private AntiCheatDetector() {
	}

	public static boolean isAutoAdapt() {
		return autoAdapt;
	}

	public static void setAutoAdapt(boolean autoAdapt) {
		AntiCheatDetector.autoAdapt = autoAdapt;
	}

	public static void setAllowBlatantOverride(boolean allow) {
		allowBlatantOverride = allow;
		if (allow) {
			unlockBlatant();
			applyOverdrive();
		} else if (decided && profile != AntiCheatProfile.VANILLA) {
			disableBlatant();
			applyConservativeLimits();
			applyLockedCps(profile);
			if (profile == AntiCheatProfile.STRICT_SIMULATION) {
				setModuleEnabled("CrystalAura", false);
			}
		}
	}

	public static AntiCheatProfile getProfile() {
		return profile;
	}

	public static void onJoin() {
		reset();
	}

	/**
	 * Restarts classification after a play join, a dimension change, or a Velocity
	 * backend transfer. Modern forwarding keeps the same connection, so JOIN does not fire again.
	 */
	public static void reset() {
		resetSample();
		Minecraft mc = Minecraft.getInstance();
		if (mc.hasSingleplayerServer() || mc.getCurrentServer() == null) {
			finish(AntiCheatProfile.VANILLA);
			return;
		}
		ServerData server = mc.getCurrentServer();
		String ip = server.ip;
		if (ip != null && ip.toLowerCase(Locale.ROOT).contains("donutsmp")) {
			finish(AntiCheatProfile.STRICT_SIMULATION);
			return;
		}
		sampling = true;
		windowStartNanos = System.nanoTime();
	}

	public static void onDisconnect() {
		resetSample();
	}

	public static void onPingPacket() {
		if (!sampling || decided) {
			return;
		}
		long now = System.nanoTime();
		if (windowStartNanos == 0L || now - windowStartNanos > STRICT_WINDOW_NANOS) {
			return;
		}
		pings++;
		if (pings >= STRICT_PING_COUNT) {
			finish(AntiCheatProfile.STRICT_SIMULATION);
		}
	}

	public static void tick() {
		if (decided && profile != AntiCheatProfile.VANILLA && !allowBlatantOverride) {
			disableBlatant();
		}
		if (!sampling || decided) {
			return;
		}
		ticks++;
		if (ticks >= SAMPLE_TICKS) {
			finish(AntiCheatProfile.STANDARD_CHECK);
		}
	}

	public static void cycleProfile() {
		AntiCheatProfile[] values = AntiCheatProfile.values();
		applyProfile(values[(profile.ordinal() + 1) % values.length]);
	}

	public static void applyProfile(AntiCheatProfile next) {
		profile = next;
		sampling = false;
		decided = true;
		switch (next) {
			case STRICT_SIMULATION -> applyStrict();
			case STANDARD_CHECK -> applyStandard();
			case VANILLA -> applyVanilla();
		}
	}

	private static void finish(AntiCheatProfile detected) {
		sampling = false;
		decided = true;
		if (!autoAdapt) {
			return;
		}
		applyProfile(detected);
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal(
				"[ZeroShift] Detected " + detected.name() + " — Auto-adapted settings."
			));
		}
	}

	private static void resetSample() {
		sampling = false;
		decided = false;
		ticks = 0;
		pings = 0;
		windowStartNanos = 0L;
	}

	private static void applyOverdrive() {
		setNumber("KillAura", "Range", 5.5);
		setNumber("KillAura", "Multi-Target", 3.0);
		setNumber("Reach", "Distance", 5.5);
		setNumber("CrystalAura", "Tick Delay", 0.0);
		setNumber("Speed", "Multiplier", 2.5);
		setNumber("Flight", "Fly Speed", 2.5);
		setNumber("SuperStrafe", "Cooldown Ticks", 0.0);
		setNumber("Scaffold", "Extend", 2.0);
		setBoolean("Scaffold", "Fast Tower", true);
		setNumber("Timer", "Speed", 1.75);
		setModuleEnabled("FastEat", true);
		setBoolean("FastEat", "Packet Burst", true);
		setNumber("FastEat", "Burst Packets", 32.0);
		setNumber("ChestStealer", "Delay", 0.0);
		setNumber("AutoArmor", "Delay", 0.0);
		setNumber("KillAura", "CPS", 100.0);
		setNumber("TriggerBot", "Min CPS", 100.0);
		setNumber("TriggerBot", "Max CPS", 100.0);
		setBoolean("TriggerBot", "Require Cooldown", false);
	}

	private static void applyConservativeLimits() {
		setNumber("KillAura", "Range", 4.2);
		setNumber("KillAura", "Multi-Target", 1.0);
		setNumber("Reach", "Distance", 4.2);
		setNumber("CrystalAura", "Place Range", 4.0);
		setNumber("CrystalAura", "Break Range", 4.0);
		setNumber("CrystalAura", "Tick Delay", 1.0);
		setNumber("Speed", "Multiplier", 1.5);
		setNumber("Flight", "Fly Speed", 1.25);
		setNumber("Strafe", "Boost", 1.0);
		setNumber("FastClimb", "Climb Speed", 0.2);
		setBoolean("Step", "Legit Jump Mode", true);
		setNumber("Step", "Step Height", 1.0);
		setNumber("SuperStrafe", "Cooldown Ticks", 15.0);
		setNumber("SuperStrafe", "Distance", 6.0);
		setNumber("Scaffold", "Extend", 0.0);
		setBoolean("Scaffold", "Keep Y", true);
		setBoolean("Scaffold", "Fast Tower", false);
		setNumber("Timer", "Speed", 1.25);
		setBoolean("FastEat", "Packet Burst", false);
		setNumber("FastEat", "Burst Packets", 20.0);
		setNumber("ChestStealer", "Delay", 80.0);
		setNumber("AutoArmor", "Delay", 150.0);
	}

	private static void applyStrict() {
		// Grim / DonutSMP: leave knockback untouched and rely on JumpReset only.
		if (allowBlatantOverride) {
			applyOverdrive();
		} else {
			disableBlatant();
			applyConservativeLimits();
		}
		setModuleEnabled("Velocity", false);
		setModuleEnabled("KeepSprint", false);
		setModuleEnabled("Strafe", false);
		setModuleEnabled("FastClimb", false);
		setModuleEnabled("Criticals", false);
		if (!allowBlatantOverride) {
			setModuleEnabled("CrystalAura", false);
		}

		setModuleEnabled("JumpReset", true);
		setNumber("JumpReset", "Chance", 85.0);

		setModuleEnabled("TriggerBot", true);
		setNumber("TriggerBot", "Reach", 3.0);
		if (!allowBlatantOverride) {
			applyLockedCps(AntiCheatProfile.STRICT_SIMULATION);
		}

		setModuleEnabled("AimAssist", true);
		setNumber("AimAssist", "Speed", 2.5);
		setNumber("AimAssist", "FOV", 70.0);
		setBoolean("AimAssist", "Only While Clicking", true);

		setModuleEnabled("AutoSprint", true);
		setModuleEnabled("SafeWalk", true);

		setModuleEnabled("AutoTotem", true);
		setNumber("AutoTotem", "Delay Ticks", 2.0);

		setModuleEnabled("ESP", true);
		setModuleEnabled("NameTags", true);
		setModuleEnabled("NoHurtCam", true);
		setModuleEnabled("HUD", true);

		setModuleEnabled("NoSlow", true);
		setBoolean("NoSlow", "Legit Jump-Eat", true);
		setNumber("NoSlow", "Speed Multiplier", 0.2);
		if (!allowBlatantOverride) {
			setModuleEnabled("FastEat", true);
			setBoolean("FastEat", "Swap Back", true);
		}
	}

	private static void applyStandard() {
		// Vulcan flags Velocity (Vertical) when vertical knockback is reduced. Keep 100% vertical.
		if (allowBlatantOverride) {
			applyOverdrive();
		} else {
			disableBlatant();
			applyConservativeLimits();
		}
		setModuleEnabled("Velocity", true);
		setNumber("Velocity", "Horizontal", 0.90);
		setNumber("Velocity", "Vertical", 1.0);
		setModuleEnabled("JumpReset", true);
		setNumber("JumpReset", "Chance", 85.0);

		setModuleEnabled("TriggerBot", true);
		setNumber("TriggerBot", "Reach", 3.0);
		if (!allowBlatantOverride) {
			applyLockedCps(AntiCheatProfile.STANDARD_CHECK);
		}

		setModuleEnabled("AutoSprint", true);
		setModuleEnabled("Strafe", true);
		setNumber("Strafe", "Air Control", 0.85);
		setModuleEnabled("MaceSwap", true);

		setModuleEnabled("AutoTotem", true);
		setNumber("AutoTotem", "Delay Ticks", 1.0);

		setModuleEnabled("ESP", true);
		setModuleEnabled("NameTags", true);
		setModuleEnabled("NoHurtCam", true);
		setModuleEnabled("HUD", true);
		setModuleEnabled("KeepSprint", false);

		setModuleEnabled("NoSlow", true);
		setBoolean("NoSlow", "Legit Jump-Eat", true);
		setNumber("NoSlow", "Speed Multiplier", 0.2);
		if (!allowBlatantOverride) {
			setModuleEnabled("FastEat", true);
			setBoolean("FastEat", "Swap Back", true);
		}
	}

	private static void applyVanilla() {
		unlockBlatant();
		applyOverdrive();
		setModuleEnabled("Velocity", true);
		setNumber("Velocity", "Horizontal", 0.0);
		setNumber("Velocity", "Vertical", 0.0);
		setModuleEnabled("KeepSprint", true);
		setModuleEnabled("CrystalAura", true);
		setModuleEnabled("Criticals", true);
		setModuleEnabled("Strafe", true);
		setModuleEnabled("FastClimb", true);
		setModuleEnabled("AutoSprint", true);
		setModuleEnabled("AutoTotem", true);
		setModuleEnabled("ESP", true);
		setModuleEnabled("HUD", true);

		setModuleEnabled("NoSlow", true);
		setBoolean("NoSlow", "Legit Jump-Eat", false);
		setNumber("NoSlow", "Speed Multiplier", 1.0);
	}

	private static void disableBlatant() {
		if (allowBlatantOverride) {
			return;
		}
		for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
			Module module = ModuleManager.MODULES.get(i);
			if (module.getCategory() != Module.Category.BLATANT || !module.isEnabled()) {
				continue;
			}
			forcedOff.add(module.getName());
			module.setEnabled(false);
		}
	}

	private static void unlockBlatant() {
		if (forcedOff.isEmpty()) {
			return;
		}
		List<String> names = List.copyOf(forcedOff);
		forcedOff.clear();
		for (int i = 0; i < names.size(); i++) {
			Module module = moduleByName(names.get(i));
			if (module != null && module.getCategory() == Module.Category.BLATANT) {
				module.setEnabled(true);
			}
		}
	}

	private static void applyLockedCps(AntiCheatProfile locked) {
		if (locked == AntiCheatProfile.STRICT_SIMULATION) {
			setNumber("TriggerBot", "Min CPS", 10.0);
			setNumber("TriggerBot", "Max CPS", 14.0);
			setNumber("KillAura", "CPS", 14.0);
			setBoolean("TriggerBot", "Require Cooldown", true);
			return;
		}
		if (locked == AntiCheatProfile.STANDARD_CHECK) {
			setNumber("TriggerBot", "Min CPS", 12.0);
			setNumber("TriggerBot", "Max CPS", 16.0);
			setNumber("KillAura", "CPS", 16.0);
			setBoolean("TriggerBot", "Require Cooldown", true);
		}
	}

	private static void setModuleEnabled(String name, boolean enabled) {
		Module module = moduleByName(name);
		if (module != null) {
			module.setEnabled(enabled);
		}
	}

	private static void setNumber(String moduleName, String settingName, double value) {
		Setting setting = settingByName(moduleName, settingName);
		if (setting instanceof NumberSetting number) {
			number.setValue(value);
		}
	}

	private static void setBoolean(String moduleName, String settingName, boolean enabled) {
		Setting setting = settingByName(moduleName, settingName);
		if (setting instanceof BooleanSetting toggle) {
			toggle.setEnabled(enabled);
		}
	}

	private static Setting settingByName(String moduleName, String settingName) {
		Module module = moduleByName(moduleName);
		if (module == null) {
			return null;
		}
		List<Setting> settings = module.getSettings();
		for (int i = 0; i < settings.size(); i++) {
			Setting setting = settings.get(i);
			if (settingName.equals(setting.getName())) {
				return setting;
			}
		}
		return null;
	}

	private static Module moduleByName(String name) {
		for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
			Module module = ModuleManager.MODULES.get(i);
			if (name.equals(module.getName())) {
				return module;
			}
		}
		return null;
	}
}
