package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import org.lwjgl.glfw.GLFW;

public class NoHurtCam extends Module {
	public NoHurtCam() {
		super("NoHurtCam", Category.RENDER, GLFW.GLFW_KEY_J);
		setDescription("Removes screen shake when taking damage.");
	}
}
