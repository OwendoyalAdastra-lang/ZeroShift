package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec2;
import org.lwjgl.glfw.GLFW;

public class NoClip extends Module {
	private final NumberSetting speed = new NumberSetting("Speed", this, 0.8, 0.2, 5.0, 0.1);

	public NoClip() {
		super("NoClip", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Lets you fly and phase smoothly through solid walls, floors, and ceilings.");
		addSetting(speed);
	}

	public static boolean isActiveFor(Entity entity) {
		Minecraft mc = Minecraft.getInstance();
		NoClip module = ModuleManager.getModule(NoClip.class);
		return module != null && module.isEnabled() && mc.player != null && entity == mc.player;
	}

	@Override
	public void onDisable() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		player.noPhysics = false;
		Flight flight = ModuleManager.getModule(Flight.class);
		if (flight == null || !flight.isEnabled()) {
			player.getAbilities().flying = false;
		}
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || player.input == null) {
			return;
		}
		player.noPhysics = true;
		player.setOnGround(false);
		player.getAbilities().flying = true;
		player.resetFallDistance();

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
		if (length < 1.0E-4) {
			player.setDeltaMovement(0.0, 0.0, 0.0);
			return;
		}
		double scale = speed.getValue() / length;
		player.setDeltaMovement(wishX * scale, wishY * scale, wishZ * scale);
	}
}
