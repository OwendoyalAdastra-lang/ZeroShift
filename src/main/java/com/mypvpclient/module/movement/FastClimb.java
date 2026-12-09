package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class FastClimb extends Module {
	private final NumberSetting climbSpeed = new NumberSetting("Climb Speed", this, 0.2, 0.1, 3.0, 0.05);

	public FastClimb() {
		super("FastClimb", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Sets upward ladder and vine speed. Default 0.2 blocks/tick, up to 3.0.");
		addSetting(climbSpeed);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !mc.player.onClimbable()) {
			return;
		}
		if (!mc.player.horizontalCollision && !mc.player.input.hasForwardImpulse()) {
			return;
		}

		Vec3 velocity = mc.player.getDeltaMovement();
		if (velocity.y <= 0.0) {
			return;
		}
		mc.player.setDeltaMovement(velocity.x, climbSpeed.getValue(), velocity.z);
	}
}
