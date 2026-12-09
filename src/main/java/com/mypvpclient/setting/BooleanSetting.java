package com.mypvpclient.setting;

import com.mypvpclient.module.Module;

public class BooleanSetting extends Setting {
	private boolean enabled;

	public BooleanSetting(String name, Module parent, boolean enabled) {
		super(name, parent);
		this.enabled = enabled;
	}

	public void toggle() {
		enabled = !enabled;
	}

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}
}
