package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class Parkour extends Module {
	private static final double EDGE = 0.05;

	public Parkour() {
		super("Parkour", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically jumps at the exact edge of a block while sprinting.");
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || !mc.player.onGround() || !mc.player.isSprinting() || mc.player.isShiftKeyDown()) {
			return;
		}

		Vec3 velocity = mc.player.getDeltaMovement();
		double speed = Math.hypot(velocity.x, velocity.z);
		if (speed < 1.0e-4) {
			return;
		}
		double dirX = velocity.x / speed;
		double dirZ = velocity.z / speed;

		AABB box = mc.player.getBoundingBox();
		AABB feet = new AABB(box.minX, box.minY, box.minZ, box.maxX, Math.min(box.maxY, box.minY + EDGE), box.maxZ);
		AABB below = feet.move(dirX * EDGE, -EDGE, dirZ * EDGE);
		if (mc.level.noCollision(mc.player, below)) {
			mc.player.jumpFromGround();
		}
	}
}
