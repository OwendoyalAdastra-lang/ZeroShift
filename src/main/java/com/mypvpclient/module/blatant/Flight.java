package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec2;
import org.lwjgl.glfw.GLFW;

public class Flight extends Module {
	/** Blocks per tick at Fly Speed 1. Fly Speed 10 is ten times this cruise. */
	private static final double BASE_FLY = 0.5;
	private static final int HOVER_INTERVAL = 20;

	private final NumberSetting flySpeed = new NumberSetting("Fly Speed", this, 1.25, 0.5, 10.0, 0.25);
	private boolean savedFlying;
	private boolean savedMayfly;
	private float savedFlySpeed;
	private boolean active;
	private int ticks;

	public Flight() {
		super("Flight", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Flies on WASD plus jump and sneak. Fly Speed 10 moves at 10x the base cruise.");
		addSetting(flySpeed);
	}

	@Override
	public void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			setEnabled(false);
			return;
		}
		Abilities abilities = player.getAbilities();
		savedFlying = abilities.flying;
		savedMayfly = abilities.mayfly;
		savedFlySpeed = abilities.getFlyingSpeed();
		active = true;
		ticks = 0;
		applyFlight(player);
	}

	@Override
	public void onDisable() {
		if (!active) {
			return;
		}
		active = false;
		ticks = 0;
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		Abilities abilities = player.getAbilities();
		abilities.flying = savedFlying;
		abilities.mayfly = savedMayfly;
		abilities.setFlyingSpeed(savedFlySpeed);
	}

	@Override
	public void onTick() {
		if (!active) {
			return;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			setEnabled(false);
			return;
		}
		applyFlight(player);
		if (player.input == null) {
			return;
		}
		steer(player);
	}

	private void applyFlight(LocalPlayer player) {
		Abilities abilities = player.getAbilities();
		abilities.mayfly = true;
		abilities.flying = true;
		// Ability flying speed is an acceleration and gets reset by the server. Motion is set directly.
		abilities.setFlyingSpeed(0.0f);
	}

	private void steer(LocalPlayer player) {
		ticks++;
		Minecraft mc = Minecraft.getInstance();
		Vec2 move = player.input.getMoveVector();
		float yaw = player.getYRot() * ((float) Math.PI / 180.0f);
		float sin = Mth.sin(yaw);
		float cos = Mth.cos(yaw);
		double wishX = move.x * cos - move.y * sin;
		double wishZ = move.y * cos + move.x * sin;
		boolean jump = mc.options.keyJump.isDown();
		boolean sneak = mc.options.keyShift.isDown();
		double wishY = jump == sneak ? 0.0 : (jump ? 1.0 : -1.0);
		double length = Math.sqrt(wishX * wishX + wishY * wishY + wishZ * wishZ);
		double speed = BASE_FLY * flySpeed.getValue();
		double scale = length < 1.0E-4 ? 0.0 : speed / length;
		double vx = wishX * scale;
		double vy = wishY * scale;
		double vz = wishZ * scale;
		if (wishY == 0.0 && ticks >= HOVER_INTERVAL) {
			ticks = 0;
			vy = -0.04;
		}
		player.setDeltaMovement(vx, vy, vz);
	}
}
