package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class Freecam extends Module {
	private static final float VANILLA_FLY_SPEED = 0.05f;

	private final NumberSetting flySpeed = new NumberSetting("Fly Speed", this, 1.0, 0.2, 8.0, 0.2);

	private boolean active;
	private double x;
	private double y;
	private double z;
	private float yaw;
	private float pitch;
	private boolean noPhysics;
	private boolean flying;
	private boolean mayfly;
	private float savedFlySpeed;

	public Freecam() {
		super("Freecam", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Detaches your camera so you can fly around and scout freely.");
		addSetting(flySpeed);
	}

	public boolean isActive() {
		return active;
	}

	@Override
	public void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			setEnabled(false);
			return;
		}
		x = player.getX();
		y = player.getY();
		z = player.getZ();
		yaw = player.getYRot();
		pitch = player.getXRot();
		noPhysics = player.noPhysics;
		Abilities abilities = player.getAbilities();
		flying = abilities.flying;
		mayfly = abilities.mayfly;
		savedFlySpeed = abilities.getFlyingSpeed();
		active = true;
		applyFlight(player);
	}

	@Override
	public void onDisable() {
		if (!active) {
			return;
		}
		active = false;
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		player.snapTo(x, y, z, yaw, pitch);
		player.setYHeadRot(yaw);
		player.setDeltaMovement(Vec3.ZERO);
		player.fallDistance = 0.0;
		player.noPhysics = noPhysics;
		Abilities abilities = player.getAbilities();
		abilities.flying = flying;
		abilities.mayfly = mayfly;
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
	}

	private void applyFlight(LocalPlayer player) {
		player.noPhysics = true;
		Abilities abilities = player.getAbilities();
		abilities.mayfly = true;
		abilities.flying = true;
		abilities.setFlyingSpeed(VANILLA_FLY_SPEED * (float) flySpeed.getValue());
	}
}
