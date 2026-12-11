package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class NoHurtCam extends Module {
	private final BooleanSetting firstPersonOnly = new BooleanSetting("First Person Only", this, false);

	public NoHurtCam() {
		super("NoHurtCam", Category.RENDER, GLFW.GLFW_KEY_J);
		setDescription("Removes screen shake when taking damage.");
		addSetting(firstPersonOnly);
	}

	public boolean cancelsShake() {
		if (!firstPersonOnly.isEnabled()) {
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		return mc.options != null && mc.options.getCameraType().isFirstPerson();
	}
}
