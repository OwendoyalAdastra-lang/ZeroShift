package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class Parkour extends Module {
	private final NumberSetting edge = new NumberSetting("Edge", this, 0.05, 0.02, 0.2, 0.01);
	private final BooleanSetting requireSprint = new BooleanSetting("Require Sprint", this, true);

	public Parkour() {
		super("Parkour", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically jumps at the exact edge of a block while sprinting.");
		addSetting(edge);
		addSetting(requireSprint);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || !mc.player.onGround() || mc.player.isShiftKeyDown()) {
			return;
		}
		if (requireSprint.isEnabled() && !mc.player.isSprinting()) {
			return;
		}

		Vec3 velocity = mc.player.getDeltaMovement();
		double speed = Math.hypot(velocity.x, velocity.z);
		if (speed < 1.0e-4) {
			return;
		}
		double dirX = velocity.x / speed;
		double dirZ = velocity.z / speed;

		double reach = edge.getValue();
		AABB box = mc.player.getBoundingBox();
		AABB feet = new AABB(box.minX, box.minY, box.minZ, box.maxX, Math.min(box.maxY, box.minY + reach), box.maxZ);
		AABB below = feet.move(dirX * reach, -reach, dirZ * reach);
		if (mc.level.noCollision(mc.player, below)) {
			mc.player.jumpFromGround();
		}
	}
}
