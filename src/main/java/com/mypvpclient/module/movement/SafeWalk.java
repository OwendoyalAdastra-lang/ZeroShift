package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import org.lwjgl.glfw.GLFW;

/**
 * The ledge clip itself is {@code Player.isStayingOnGroundSurface()}, which
 * vanilla ties to sneak. {@code SafeWalkMixin} returns true for the local
 * player while this module is enabled.
 */
public class SafeWalk extends Module {
	public SafeWalk() {
		super("SafeWalk", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Prevents walking off block ledges without needing to hold sneak.");
	}
}
