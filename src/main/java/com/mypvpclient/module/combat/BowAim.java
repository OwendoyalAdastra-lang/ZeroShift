package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.FriendManager;
import com.mypvpclient.util.RotationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class BowAim extends Module {
	private static final float DELTA_CAP_SECONDS = 0.05f;
	private static final float DEGREES_PER_SPEED = 40.0f;
	private static final double RANGE = 48.0;
	private static final double ARROW_GRAVITY = 0.05;
	private static final float CROSSBOW_SPEED = 3.15f;

	private final NumberSetting speed = new NumberSetting("Speed", this, 4.0, 1.0, 10.0, 0.5);
	private long lastNanos;

	public BowAim() {
		super("BowAim", Category.COMBAT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Predicts gravity arc and smoothly aims bows/crossbows at targets.");
		addSetting(speed);
	}

	@Override
	public void onDisable() {
		lastNanos = 0L;
		RotationManager.clear();
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gui.screen() != null || !mc.player.isUsingItem()) {
			RotationManager.clear();
			return;
		}
		float projectileSpeed = projectileSpeed(mc.player.getUseItem(), mc.player.getTicksUsingItem());
		if (projectileSpeed < 0.3f) {
			RotationManager.clear();
			return;
		}

		LivingEntity target = closestVisible(mc);
		if (target == null) {
			RotationManager.clear();
			return;
		}

		Vec3 eyes = mc.player.getEyePosition();
		Vec3 point = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
		float targetYaw = (float) Math.toDegrees(Mth.atan2(-(point.x - eyes.x), point.z - eyes.z));
		float targetPitch = ballisticPitch(eyes, point, projectileSpeed);
		float maxStep = (float) speed.getValue() * frameDelta() * DEGREES_PER_SPEED;
		float yaw = mc.player.getYRot() + Mth.clamp(Mth.wrapDegrees(targetYaw - mc.player.getYRot()), -maxStep, maxStep);
		float pitch = Mth.clamp(mc.player.getXRot() + Mth.clamp(Mth.wrapDegrees(targetPitch - mc.player.getXRot()), -maxStep, maxStep), -90.0f, 90.0f);
		mc.player.setYRot(yaw);
		mc.player.setXRot(pitch);
		RotationManager.set(yaw, pitch);
	}

	private static float projectileSpeed(ItemStack stack, int ticksUsing) {
		if (stack.getItem() instanceof BowItem) {
			return BowItem.getPowerForTime(ticksUsing) * 3.0f;
		}
		if (stack.getItem() instanceof CrossbowItem) {
			return CROSSBOW_SPEED;
		}
		return 0.0f;
	}

	private static float ballisticPitch(Vec3 from, Vec3 to, float projectileSpeed) {
		double dx = to.x - from.x;
		double dy = to.y - from.y;
		double dz = to.z - from.z;
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		if (horizontal < 1.0e-4) {
			return dy > 0.0 ? -90.0f : 90.0f;
		}
		double speedSq = projectileSpeed * projectileSpeed;
		double discriminant = speedSq * speedSq - ARROW_GRAVITY * (ARROW_GRAVITY * horizontal * horizontal + 2.0 * dy * speedSq);
		if (discriminant < 0.0) {
			return (float) -Math.toDegrees(Math.atan2(dy, horizontal));
		}
		double angle = Math.atan((speedSq - Math.sqrt(discriminant)) / (ARROW_GRAVITY * horizontal));
		return (float) -Math.toDegrees(angle);
	}

	private LivingEntity closestVisible(Minecraft mc) {
		double reachSqr = RANGE * RANGE;
		Vec3 eyes = mc.player.getEyePosition();
		LivingEntity closest = null;
		double closestDistance = reachSqr;
		AABB area = mc.player.getBoundingBox().inflate(RANGE);
		for (Entity entity : mc.level.getEntities(mc.player, area, candidate -> candidate instanceof LivingEntity)) {
			if (!(entity instanceof LivingEntity living) || living == mc.player || living.isDeadOrDying() || living.isSpectator() || living.isInvisibleTo(mc.player)) {
				continue;
			}
			if (living instanceof Player player && FriendManager.isFriend(player.getName().getString())) {
				continue;
			}
			double distanceSqr = mc.player.distanceToSqr(living);
			if (distanceSqr > reachSqr || distanceSqr >= closestDistance) {
				continue;
			}
			if (!canSee(mc, eyes, living.getEyePosition())) {
				continue;
			}
			closest = living;
			closestDistance = distanceSqr;
		}
		return closest;
	}

	private static boolean canSee(Minecraft mc, Vec3 from, Vec3 to) {
		HitResult hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
		return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(from) >= to.distanceToSqr(from) - 1.0e-3;
	}

	private float frameDelta() {
		long now = System.nanoTime();
		if (lastNanos == 0L) {
			lastNanos = now;
			return 0.0f;
		}
		float delta = (now - lastNanos) / 1.0e9f;
		lastNanos = now;
		if (delta < 0.0f) {
			return 0.0f;
		}
		return Math.min(DELTA_CAP_SECONDS, delta);
	}
}
