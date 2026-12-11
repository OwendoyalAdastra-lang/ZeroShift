package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.combat.SpearItems;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * The spear's lunge speed is only a swing animation in vanilla.
 * This writes real horizontal speed while that charge is held.
 */
public class SpearBoost extends Module {
	/** Same sprint cruise Speed uses, so Boost 2 is twice sprint. */
	private static final double BASE_SPEED = 0.2873;

	private final NumberSetting boost = new NumberSetting("Boost", this, 2.0, 1.0, 8.0, 0.25);
	private final BooleanSetting onlyWhileCharging = new BooleanSetting("Only While Charging", this, true);

	public SpearBoost() {
		super("SpearBoost", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("While a spear charge is held, sets horizontal speed along your look to sprint times Boost.");
		addSetting(boost);
		addSetting(onlyWhileCharging);
	}

	@Override
	public void onPreTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.gui.screen() != null) {
			return;
		}
		if (!SpearItems.isSpear(player.getMainHandItem())) {
			return;
		}
		if (onlyWhileCharging.isEnabled() && !player.isUsingItem()) {
			return;
		}
		if (player.isInWater() || player.isInLava() || player.getAbilities().flying || player.isPassenger() || player.isFallFlying()) {
			return;
		}
		Vec3 look = player.getLookAngle();
		double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
		if (horizontal < 1.0e-4) {
			return;
		}
		double speed = BASE_SPEED * boost.getValue();
		Vec3 velocity = player.getDeltaMovement();
		player.setDeltaMovement(look.x / horizontal * speed, velocity.y, look.z / horizontal * speed);
	}
}
