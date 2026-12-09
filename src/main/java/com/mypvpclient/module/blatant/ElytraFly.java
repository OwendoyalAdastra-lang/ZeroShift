package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec2;
import org.lwjgl.glfw.GLFW;

public class ElytraFly extends Module {
	private static final double HOVER_DROP = -0.02;
	private static final double START_FALL = 0.5;

	private final NumberSetting speed = new NumberSetting("Speed", this, 2.2, 0.5, 8.0, 0.2);
	private final NumberSetting verticalSpeed = new NumberSetting("Vertical Speed", this, 1.2, 0.2, 4.0, 0.1);
	private final BooleanSetting autoStart = new BooleanSetting("Auto Start", this, true);

	public ElytraFly() {
		super("ElytraFly", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Full directional 3D Elytra flight and mid-air hover without fireworks.");
		addSetting(speed);
		addSetting(verticalSpeed);
		addSetting(autoStart);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || player.input == null || !player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
			return;
		}
		if (autoStart.isEnabled()
				&& !player.onGround()
				&& !player.isFallFlying()
				&& player.fallDistance > START_FALL
				&& player.connection != null) {
			player.connection.send(new ServerboundPlayerCommandPacket(
					player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
			player.startFallFlying();
		}
		if (!player.isFallFlying()) {
			return;
		}

		Vec2 move = player.input.getMoveVector();
		double vx = 0.0;
		double vz = 0.0;
		if (move.x != 0.0f || move.y != 0.0f) {
			float yaw = player.getYRot() * ((float) Math.PI / 180.0f);
			float sin = Mth.sin(yaw);
			float cos = Mth.cos(yaw);
			double wishX = move.x * cos - move.y * sin;
			double wishZ = move.y * cos + move.x * sin;
			double length = Math.hypot(wishX, wishZ);
			if (length > 1.0E-4) {
				double scale = speed.getValue() / length;
				vx = wishX * scale;
				vz = wishZ * scale;
			}
		}
		boolean jump = mc.options.keyJump.isDown();
		boolean sneak = mc.options.keyShift.isDown();
		double vy = jump == sneak ? HOVER_DROP : (jump ? verticalSpeed.getValue() : -verticalSpeed.getValue());
		player.setDeltaMovement(vx, vy, vz);
		player.resetFallDistance();
	}
}
