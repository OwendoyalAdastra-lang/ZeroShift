package com.mypvpclient.module;

import com.mypvpclient.config.ClientEdition;
import com.mypvpclient.setting.Setting;
import java.util.ArrayList;
import java.util.List;

public abstract class Module {
	public enum Category {
		COMBAT,
		MOVEMENT,
		RENDER,
		UTILITY,
		BLATANT,
		TROLLS
	}

	private final String name;
	private final Category category;
	private final List<Setting> settings = new ArrayList<>();
	private int keybind;
	private boolean enabled;
	private String description = "";
	/** Unset until the widget is dragged. Zero is a real on-screen position. */
	private int hudX = Integer.MIN_VALUE;
	private int hudY = Integer.MIN_VALUE;

	protected Module(String name, Category category, int keybind) {
		this(name, category, keybind, false);
	}

	protected Module(String name, Category category, int keybind, boolean enabledByDefault) {
		this.name = name;
		this.category = category;
		this.keybind = keybind;
		if (enabledByDefault) {
			setEnabled(true);
		}
	}

	public void toggle() {
		setEnabled(!enabled);
	}

	public void onEnable() {
	}

	public void onDisable() {
	}

	public void onTick() {
	}

	/** Runs at the start of the client tick, before movement packets are sent. */
	public void onPreTick() {
	}

	protected void addSetting(Setting setting) {
		settings.add(setting);
	}

	public List<Setting> getSettings() {
		return settings;
	}

	public String getDescription() {
		return description;
	}

	protected void setDescription(String description) {
		this.description = description;
	}

	public String getName() {
		return name;
	}

	public Category getCategory() {
		return category;
	}

	public int getKeybind() {
		return keybind;
	}

	public void setKeybind(int keybind) {
		this.keybind = keybind;
	}

	/** Keystrokes and TargetHUD persist a dragged corner. Other modules do not. */
	public boolean storesHudPosition() {
		return false;
	}

	public boolean hasHudPosition() {
		return hudX != Integer.MIN_VALUE;
	}

	public int getHudX() {
		return hudX;
	}

	public int getHudY() {
		return hudY;
	}

	public void setHudPosition(int x, int y) {
		hudX = x;
		hudY = y;
	}

	public int hudWidth() {
		return 0;
	}

	public int hudHeight() {
		return 0;
	}

	public int anchorX(int screenWidth) {
		return 0;
	}

	public int anchorY(int screenHeight) {
		return 0;
	}

	public boolean containsHud(double mouseX, double mouseY, int screenWidth, int screenHeight) {
		if (!storesHudPosition() || !isEnabled() || hudWidth() <= 0 || hudHeight() <= 0) {
			return false;
		}
		int x = anchorX(screenWidth);
		int y = anchorY(screenHeight);
		return mouseX >= x && mouseX < x + hudWidth() && mouseY >= y && mouseY < y + hudHeight();
	}

	public static int clampHud(int value, int size, int screen) {
		int max = Math.max(0, screen - Math.max(0, size));
		if (value < 0) {
			return 0;
		}
		if (value > max) {
			return max;
		}
		return value;
	}

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		if (enabled && !ClientEdition.isModuleAllowed(this)) {
			return;
		}
		if (this.enabled == enabled) {
			return;
		}
		this.enabled = enabled;
		if (enabled) {
			onEnable();
		} else {
			onDisable();
		}
	}
}
