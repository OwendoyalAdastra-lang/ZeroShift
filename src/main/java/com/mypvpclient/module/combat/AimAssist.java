package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.FriendManager;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class AimAssist extends Module {
	private static final float DELTA_CAP_SECONDS = 0.05f;
	private static final float DEGREES_PER_SPEED = 40.0f;

	private final NumberSetting speed = new NumberSetting("Speed", this, 3.5, 1.0, 25.0, 0.5);
	private final NumberSetting fov = new NumberSetting("FOV", this, 90.0, 30.0, 360.0, 10.0);
	private final NumberSetting range = new NumberSetting("Range", this, 4.0, 3.0, 5.0, 0.2);
	private final BooleanSetting onlyWhileClicking = new BooleanSetting("Only While Clicking", this, true);

	private long lastNanos;

	public AimAssist() {
		super("AimAssist", Category.COMBAT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Smoothly assists crosshair aim toward nearby targets within FOV.");
		addSetting(speed);
		addSetting(fov);
		addSetting(range);
		addSetting(onlyWhileClicking);
	}

	@Override
	public void onDisable() {
		lastNanos = 0L;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gui.screen() != null) {
			return;
		}
		if (onlyWhileClicking.isEnabled() && !mc.options.keyAttack.isDown()) {
			return;
		}

		LivingEntity target = closestVisible(mc);
		if (target == null) {
			return;
		}

		Vec3 eyes = mc.player.getEyePosition();
		Vec3 aim = target.getEyePosition().subtract(eyes);
		float targetYaw = (float) Math.toDegrees(Mth.atan2(-aim.x, aim.z));
		float deltaYaw = Mth.wrapDegrees(targetYaw - mc.player.getYRot());
		float maxStep = (float) speed.getValue() * frameDelta() * DEGREES_PER_SPEED;
		mc.player.setYRot(mc.player.getYRot() + Mth.clamp(deltaYaw, -maxStep, maxStep));
	}

	private LivingEntity closestVisible(Minecraft mc) {
		double reach = range.getValue();
		double reachSqr = reach * reach;
		double fovDegrees = fov.getValue();
		Vec3 eyes = mc.player.getEyePosition();
		Vec3 look = mc.player.getLookAngle();
		LivingEntity closest = null;
		double closestDistance = reachSqr;
		boolean filterBots = AntiBot.filtering();

		AABB area = mc.player.getBoundingBox().inflate(reach);
		for (Entity entity : mc.level.getEntities(mc.player, area, candidate -> candidate instanceof LivingEntity)) {
			if (!(entity instanceof LivingEntity living) || living == mc.player || living.isDeadOrDying() || living.isSpectator() || living.isInvisibleTo(mc.player)) {
				continue;
			}
			if (living instanceof Player player && FriendManager.isFriend(player.getName().getString())) {
				continue;
			}
			if (filterBots && AntiBot.isBot(living)) {
				continue;
			}
			double distanceSqr = mc.player.distanceToSqr(living);
			if (distanceSqr > reachSqr || distanceSqr >= closestDistance) {
				continue;
			}
			Vec3 toEyes = living.getEyePosition().subtract(eyes);
			double length = toEyes.length();
			if (length < 1.0e-4) {
				continue;
			}
			double dot = look.dot(toEyes) / length;
			if (dot > 1.0) {
				dot = 1.0;
			} else if (dot < -1.0) {
				dot = -1.0;
			}
			double angle = Math.toDegrees(Math.acos(dot));
			if (angle > fovDegrees || !canSee(mc, eyes, living.getEyePosition())) {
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
