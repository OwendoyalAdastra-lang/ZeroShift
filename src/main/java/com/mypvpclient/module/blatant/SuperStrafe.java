package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class SuperStrafe extends Module {
	private static final double STEP = 0.5;
	private static final double COMBAT_RANGE = 8.0;

	private final NumberSetting distance = new NumberSetting("Distance", this, 6.0, 3.0, 32.0, 0.5);
	private final NumberSetting cooldownTicks = new NumberSetting("Cooldown Ticks", this, 15.0, 0.0, 40.0, 1.0);
	private final BooleanSetting instantBlink = new BooleanSetting("Instant Blink", this, true);
	private final BooleanSetting onlyInCombat = new BooleanSetting("Only In Combat", this, false);
	private int cooldown;

	public SuperStrafe() {
		super("SuperStrafe", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Dashes or blinks laterally up to 32 blocks. Cooldown Ticks can be 0.");
		addSetting(distance);
		addSetting(cooldownTicks);
		addSetting(instantBlink);
		addSetting(onlyInCombat);
	}

	@Override
	public void onDisable() {
		cooldown = 0;
	}

	@Override
	public void onTick() {
		if (cooldown > 0) {
			cooldown--;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || cooldown > 0) {
			return;
		}
		boolean left = mc.options.keyLeft.isDown();
		boolean right = mc.options.keyRight.isDown();
		if (left == right) {
			return;
		}
		if (onlyInCombat.isEnabled() && !hasCombatTarget(mc)) {
			return;
		}

		float yaw = mc.player.getYRot() + (left ? 90.0f : -90.0f);
		double radians = Math.toRadians(yaw);
		double dirX = -Mth.sin(radians);
		double dirZ = Mth.cos(radians);
		double reach = distance.getValue();
		Vec3 origin = mc.player.position();
		Vec3 safePos = origin;
		double safeTravel = 0.0;
		for (double traveled = STEP; traveled <= reach + 1.0E-4; traveled += STEP) {
			Vec3 stepOffset = new Vec3(dirX * traveled, 0.0, dirZ * traveled);
			if (!mc.level.noCollision(mc.player, mc.player.getBoundingBox().move(stepOffset))) {
				break;
			}
			safeTravel = traveled;
			safePos = new Vec3(origin.x + stepOffset.x, origin.y, origin.z + stepOffset.z);
		}

		if (instantBlink.isEnabled()) {
			if (safeTravel <= 0.0) {
				return;
			}
			mc.player.setPos(safePos.x, safePos.y, safePos.z);
			mc.player.fallDistance = 0.0;
		} else {
			Vec3 velocity = mc.player.getDeltaMovement();
			double burst = reach * 0.35;
			mc.player.setDeltaMovement(dirX * burst, velocity.y, dirZ * burst);
		}
		cooldown = (int) cooldownTicks.getValue();
	}

	private static boolean hasCombatTarget(Minecraft mc) {
		double maxSqr = COMBAT_RANGE * COMBAT_RANGE;
		AABB area = mc.player.getBoundingBox().inflate(COMBAT_RANGE);
		for (Entity entity : mc.level.getEntities(mc.player, area, candidate -> candidate instanceof LivingEntity)) {
			if (!(entity instanceof LivingEntity living) || living == mc.player || living instanceof ArmorStand) {
				continue;
			}
			if (living.isRemoved() || !living.isAlive() || living.isDeadOrDying() || living.isSpectator()) {
				continue;
			}
			if (mc.player.distanceToSqr(living) <= maxSqr) {
				return true;
			}
		}
		return false;
	}
}
