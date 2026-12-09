package com.mypvpclient.util;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;

/**
 * Holds an assisted look so Panic can drop it.
 * {@link #setSilentRotation} is applied to outgoing movement packets and does not move the camera.
 */
public final class RotationManager {
	private static boolean active;
	private static boolean silent;
	private static boolean moveFix;
	private static float yaw;
	private static float pitch;

	private RotationManager() {
	}

	public static void set(float yaw, float pitch) {
		RotationManager.yaw = yaw;
		RotationManager.pitch = pitch;
		active = true;
	}

	public static void setSilentRotation(float yaw, float pitch) {
		setSilentRotation(yaw, pitch, false);
	}

	public static void setSilentRotation(float yaw, float pitch, boolean moveFix) {
		RotationManager.yaw = yaw;
		RotationManager.pitch = pitch;
		active = true;
		silent = true;
		RotationManager.moveFix = moveFix;
	}

	/** Attack packets this tick keep the angles they send. Silent look applies again after them. */
	public static void suppressSilent() {
		silent = false;
		moveFix = false;
	}

	public static void clear() {
		active = false;
		silent = false;
		moveFix = false;
	}

	public static void clearRotation() {
		clear();
	}

	public static boolean isSilent() {
		return silent;
	}

	public static boolean isMoveFix() {
		return silent && moveFix;
	}

	/**
	 * Camera-relative WASD keeps the same world velocity once the server yaw is the silent look.
	 * Delta is camera yaw minus silent yaw, matching {@code strafe * cos - forward * sin}.
	 */
	public static Vec2 fixMovement(Vec2 move, float clientYaw) {
		float delta = (clientYaw - yaw) * ((float) Math.PI / 180.0f);
		float cos = Mth.cos(delta);
		float sin = Mth.sin(delta);
		float forward = move.y;
		float strafe = move.x;
		return new Vec2(strafe * cos - forward * sin, forward * cos + strafe * sin);
	}

	public static boolean isActive() {
		return active;
	}

	public static float getYaw() {
		return yaw;
	}

	public static float getPitch() {
		return pitch;
	}
}
