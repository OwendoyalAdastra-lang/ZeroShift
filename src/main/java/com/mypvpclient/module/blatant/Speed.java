package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class Speed extends Module {
	/** Vanilla sprint cruise, so Multiplier 10 is about ten times sprint speed. */
	private static final double BASE_SPEED = 0.2873;

	private final NumberSetting multiplier = new NumberSetting("Multiplier", this, 1.5, 1.0, 10.0, 0.25);

	public Speed() {
		super("Speed", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Sets ground and air WASD speed to sprint base times Multiplier, up to 10x.");
		addSetting(multiplier);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.input == null) {
			return;
		}
		if (mc.player.isInWater() || mc.player.isInLava() || mc.player.getAbilities().flying || mc.player.isPassenger() || mc.player.isFallFlying()) {
			return;
		}
		Vec2 move = mc.player.input.getMoveVector();
		if (move.x == 0.0f && move.y == 0.0f) {
			return;
		}
		float yaw = mc.player.getYRot() * ((float) Math.PI / 180.0f);
		float sin = Mth.sin(yaw);
		float cos = Mth.cos(yaw);
		double dirX = move.x * cos - move.y * sin;
		double dirZ = move.y * cos + move.x * sin;
		double length = Math.hypot(dirX, dirZ);
		if (length < 1.0E-4) {
			return;
		}
		dirX /= length;
		dirZ /= length;
		double speed = BASE_SPEED * multiplier.getValue();
		Vec3 velocity = mc.player.getDeltaMovement();
		mc.player.setDeltaMovement(dirX * speed, velocity.y, dirZ * speed);
	}
}
