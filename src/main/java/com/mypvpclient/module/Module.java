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
