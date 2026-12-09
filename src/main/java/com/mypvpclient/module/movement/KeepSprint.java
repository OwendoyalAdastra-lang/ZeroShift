package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import org.lwjgl.glfw.GLFW;

/**
 * The sprint slowdown itself is applied from {@code PlayerEntityMixin} while this module is enabled.
 */
public class KeepSprint extends Module {
	public KeepSprint() {
		super("KeepSprint", Category.MOVEMENT, GLFW.GLFW_KEY_K);
		setDescription("Maintains full sprint momentum when hitting targets.");
	}
}
