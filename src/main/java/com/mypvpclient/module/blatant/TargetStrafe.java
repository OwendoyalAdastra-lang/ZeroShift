package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.FriendManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class TargetStrafe extends Module {
	private final NumberSetting radius = new NumberSetting("Radius", this, 2.5, 1.5, 4.5, 0.25);
	private final NumberSetting strafeSpeed = new NumberSetting("Strafe Speed", this, 0.55, 0.25, 1.2, 0.05);
	private final BooleanSetting rapidZigZag = new BooleanSetting("Rapid Zig-Zag", this, true);
	private final NumberSetting switchInterval = new NumberSetting("Switch Interval", this, 6.0, 2.0, 20.0, 1.0);
	private int strafeDirection = 1;
	private int directionTicks;
	private LivingEntity currentTarget;

	public TargetStrafe() {
		super("TargetStrafe", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Rapidly strafes left and right around your combat target in HvH fights.");
		addSetting(radius);
		addSetting(strafeSpeed);
		addSetting(rapidZigZag);
		addSetting(switchInterval);
	}

	@Override
	public void onDisable() {
		strafeDirection = 1;
		directionTicks = 0;
		currentTarget = null;
	}

	public void clearTarget() {
		currentTarget = null;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.player.isPassenger()) {
			currentTarget = null;
			return;
		}
		if (!sameLevel(mc, currentTarget)) {
			currentTarget = null;
		}
		LivingEntity target = selectTarget(mc);
		currentTarget = target;
		if (target == null) {
			return;
		}
		Vec2 input = mc.player.input.getMoveVector();
		boolean moving = input.x * input.x + input.y * input.y > 1.0E-4;
		if (!mc.options.keyJump.isDown() && !moving) {
			return;
		}
		if (rapidZigZag.isEnabled()) {
			directionTicks++;
			int interval = Math.max(1, (int) switchInterval.getValue());
			if (mc.player.horizontalCollision || directionTicks >= interval) {
				strafeDirection = -strafeDirection;
				directionTicks = 0;
			}
		}

		double orbit = radius.getValue();
		double speed = strafeSpeed.getValue();
		double dx = mc.player.getX() - target.getX();
		double dz = mc.player.getZ() - target.getZ();
		double angle = Math.atan2(dz, dx);
		double step = speed / Math.max(orbit, 0.25) * strafeDirection;
		double next = angle + step;
		double wantX = target.getX() + Math.cos(next) * orbit;
		double wantZ = target.getZ() + Math.sin(next) * orbit;
		double vx = wantX - mc.player.getX();
		double vz = wantZ - mc.player.getZ();
		double length = Math.hypot(vx, vz);
		if (length < 1.0E-4) {
			return;
		}
		double scale = speed / length;
		Vec3 velocity = mc.player.getDeltaMovement();
		mc.player.setDeltaMovement(vx * scale, velocity.y, vz * scale);
	}

	private LivingEntity selectTarget(Minecraft mc) {
		double maxDistance = radius.getValue() + 2.0;
		KillAura aura = ModuleManager.getModule(KillAura.class);
		if (aura != null) {
			LivingEntity auraTarget = aura.target();
			if (valid(mc, auraTarget, maxDistance)) {
				return auraTarget;
			}
		}
		if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity lookedAt
				&& valid(mc, lookedAt, maxDistance)) {
			return lookedAt;
		}
		return nearest(mc, maxDistance);
	}

	private LivingEntity nearest(Minecraft mc, double maxDistance) {
		double maxSqr = maxDistance * maxDistance;
		LivingEntity closest = null;
		double closestDistance = maxSqr;
		AABB area = mc.player.getBoundingBox().inflate(maxDistance);
		for (Entity entity : mc.level.getEntities(mc.player, area, candidate -> candidate instanceof LivingEntity)) {
			if (!(entity instanceof LivingEntity living) || !valid(mc, living, maxDistance)) {
				continue;
			}
			double distanceSqr = mc.player.distanceToSqr(living);
			if (distanceSqr >= closestDistance) {
				continue;
			}
			closest = living;
			closestDistance = distanceSqr;
		}
		return closest;
	}

	private static boolean sameLevel(Minecraft mc, LivingEntity living) {
		return living != null && !living.isRemoved() && living.isAlive() && living.level() == mc.level;
	}

	private static boolean valid(Minecraft mc, LivingEntity living, double maxDistance) {
		if (living == null || living == mc.player || living instanceof ArmorStand) {
			return false;
		}
		if (!sameLevel(mc, living) || living.isDeadOrDying() || living.isSpectator()) {
			return false;
		}
		if (living instanceof Player player && FriendManager.isFriend(player.getName().getString())) {
			return false;
		}
		return mc.player.distanceTo(living) <= maxDistance;
	}
}
