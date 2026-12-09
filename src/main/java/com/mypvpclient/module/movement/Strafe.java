package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.AntiCheatDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * 26.2 stores the old forwardImpulse and leftImpulse locals in
 * {@code ClientInput.getMoveVector()}: x is strafe, y is forward.
 */
public class Strafe extends Module {
	private final NumberSetting airControl = new NumberSetting("Air Control", this, 0.85, 0.2, 1.0, 0.05);
	private final NumberSetting boost = new NumberSetting("Boost", this, 1.0, 1.0, 8.0, 0.25);

	public Strafe() {
		super("Strafe", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Redirects horizontal momentum in mid-air. Boost applies in VANILLA or with Blatant Lock off.");
		addSetting(airControl);
		addSetting(boost);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.onGround() || mc.player.isInWater() || mc.player.isInLava() || mc.player.isFallFlying()) {
			return;
		}
		if (mc.player.isPassenger() || mc.player.getAbilities().flying) {
			return;
		}

		Vec2 move = mc.player.input.getMoveVector();
		if (move.x == 0.0f && move.y == 0.0f) {
			return;
		}

		Vec3 velocity = mc.player.getDeltaMovement();
		double speed = Math.hypot(velocity.x, velocity.z);
		if (speed < 1.0e-4) {
			return;
		}

		float yaw = mc.player.getYRot() * ((float) Math.PI / 180.0f);
		float sin = Mth.sin(yaw);
		float cos = Mth.cos(yaw);
		double wishX = move.x * cos - move.y * sin;
		double wishZ = move.y * cos + move.x * sin;
		double wishLength = Math.hypot(wishX, wishZ);
		if (wishLength < 1.0e-4) {
			return;
		}
		wishX /= wishLength;
		wishZ /= wishLength;

		double dirX = velocity.x / speed;
		double dirZ = velocity.z / speed;
		double control = airControl.getValue();
		double blendedX = dirX + (wishX - dirX) * control;
		double blendedZ = dirZ + (wishZ - dirZ) * control;
		double blendedLength = Math.hypot(blendedX, blendedZ);
		if (blendedLength < 1.0e-4) {
			return;
		}

		double scale = speed / blendedLength * strafeBoost();
		mc.player.setDeltaMovement(blendedX * scale, velocity.y, blendedZ * scale);
	}

	private double strafeBoost() {
		if (AntiCheatDetector.getProfile() != AntiCheatDetector.AntiCheatProfile.VANILLA
				&& !AntiCheatDetector.allowBlatantOverride) {
			return 1.0;
		}
		return boost.getValue();
	}
}
