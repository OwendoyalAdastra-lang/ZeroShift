package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.FriendManager;
import com.mypvpclient.util.RotationManager;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class ProjectileControl extends Module {
	private static final double RANGE = 64.0;
	private static final int SIM_STEPS = 80;
	private static boolean hooked;

	private final BooleanSetting fastBow = new BooleanSetting("FastBow", this, true);
	private final NumberSetting chargeTicks = new NumberSetting("Charge Ticks", this, 2.0, 1.0, 10.0, 1.0);
	private final NumberSetting throwBoost = new NumberSetting("Throw Boost", this, 2.0, 1.0, 3.5, 0.25);
	private final BooleanSetting silentLock = new BooleanSetting("Silent Lock", this, true);

	private Vec3 savedVelocity;
	private boolean restoreVelocity;
	private boolean aimed;
	private float aimYaw;
	private float aimPitch;

	public ProjectileControl() {
		super("ProjectileControl", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Instant full-power FastBow, momentum-boosted Ender Pearls/Wind Charges, and silent trajectory lock.");
		addSetting(fastBow);
		addSetting(chargeTicks);
		addSetting(throwBoost);
		addSetting(silentLock);
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		UseItemCallback.EVENT.register(this::onItemUse);
	}

	@Override
	public void onDisable() {
		restoreVelocityNow();
		aimed = false;
		RotationManager.clearRotation();
	}

	@Override
	public void onPreTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			return;
		}
		if (restoreVelocity) {
			player.setDeltaMovement(savedVelocity);
			restoreVelocity = false;
			savedVelocity = null;
		}
		aimed = false;
		if (silentLock.isEnabled()) {
			lockTrajectory(mc, player);
		}
		if (fastBow.isEnabled()
				&& player.isUsingItem()
				&& player.getUseItem().is(Items.BOW)
				&& player.getTicksUsingItem() >= (int) chargeTicks.getValue()) {
			fireFastBow(mc, player);
		}
		if (throwBoost.getValue() > 1.0
				&& player.isUsingItem()
				&& player.getUseItem().is(Items.TRIDENT)
				&& player.getTicksUsingItem() >= TridentItem.THROW_THRESHOLD_TIME
				&& mc.options != null
				&& !mc.options.keyUse.isDown()) {
			boost(player);
		}
	}

	private InteractionResult onItemUse(Player player, Level level, InteractionHand hand) {
		if (!isEnabled() || !(player instanceof LocalPlayer local) || throwBoost.getValue() <= 1.0) {
			return InteractionResult.PASS;
		}
		ItemStack stack = local.getItemInHand(hand);
		if (stack.is(Items.ENDER_PEARL) || stack.is(Items.WIND_CHARGE) || stack.is(Items.TRIDENT)) {
			// Trident use starts the charge. The throw itself is boosted on pre-tick at release.
			if (!stack.is(Items.TRIDENT)) {
				boost(local);
			}
		}
		return InteractionResult.PASS;
	}

	private void lockTrajectory(Minecraft mc, LocalPlayer player) {
		Shot shot = shotFor(player);
		if (shot == null) {
			return;
		}
		LivingEntity target = nearestTarget(mc, player);
		if (target == null) {
			return;
		}
		Vec3 eyes = player.getEyePosition();
		Vec3 base = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
		Vec3 motion = target.getDeltaMovement();
		Vec3 point = base;
		int ticks = 0;
		float yaw = 0.0f;
		float pitch = 0.0f;
		for (int pass = 0; pass < 3; pass++) {
			point = base.add(motion.scale(ticks));
			yaw = (float) Math.toDegrees(Mth.atan2(-(point.x - eyes.x), point.z - eyes.z));
			Sample solved = solve(eyes, point, yaw, shot, player.getDeltaMovement());
			pitch = solved.pitch;
			ticks = solved.ticks;
		}
		aimYaw = yaw;
		aimPitch = pitch;
		aimed = true;
		RotationManager.setSilentRotation(yaw, pitch, false);
	}

	private void fireFastBow(Minecraft mc, LocalPlayer player) {
		if (player.connection != null) {
			boolean onGround = player.onGround();
			boolean horizontalCollision = player.horizontalCollision;
			if (aimed) {
				player.connection.send(new ServerboundMovePlayerPacket.Rot(aimYaw, aimPitch, onGround, horizontalCollision));
			}
			for (int i = 0; i < 20; i++) {
				player.connection.send(new ServerboundMovePlayerPacket.StatusOnly(onGround, horizontalCollision));
			}
		}
		if (mc.gameMode != null) {
			mc.gameMode.releaseUsingItem(player);
		}
	}

	private void boost(LocalPlayer player) {
		double scale = (throwBoost.getValue() - 1.0) * 0.85;
		if (scale <= 0.0) {
			return;
		}
		Vec3 original = restoreVelocity && savedVelocity != null ? savedVelocity : player.getDeltaMovement();
		if (!restoreVelocity) {
			savedVelocity = original;
			restoreVelocity = true;
		}
		Vec3 look = player.getLookAngle();
		player.setDeltaMovement(original.add(look.x * scale, look.y * scale, look.z * scale));
	}

	private void restoreVelocityNow() {
		if (!restoreVelocity || savedVelocity == null) {
			restoreVelocity = false;
			return;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			player.setDeltaMovement(savedVelocity);
		}
		savedVelocity = null;
		restoreVelocity = false;
	}

	private Shot shotFor(LocalPlayer player) {
		ItemStack stack = lockStack(player);
		if (stack.isEmpty()) {
			return null;
		}
		if (stack.is(Items.BOW)) {
			// FastBow's packet burst is meant to count as a full draw, so the arc uses charge 20.
			int ticks = 20;
			if (!fastBow.isEnabled() && player.isUsingItem() && player.getUseItem().is(Items.BOW)) {
				ticks = Math.max(1, player.getTicksUsingItem());
			}
			float speed = Math.max(0.1f, BowItem.getPowerForTime(ticks) * 3.0f);
			return new Shot(speed, 0.05, 0.99);
		}
		if (stack.is(Items.CROSSBOW)) {
			return new Shot(3.15, 0.05, 0.99);
		}
		if (stack.is(Items.ENDER_PEARL)) {
			return new Shot(1.5, 0.03, 0.99);
		}
		if (stack.is(Items.WIND_CHARGE)) {
			return new Shot(1.5, 0.0, 0.95);
		}
		return null;
	}

	private static ItemStack lockStack(LocalPlayer player) {
		if (player.isUsingItem() && isLockItem(player.getUseItem())) {
			return player.getUseItem();
		}
		if (isLockItem(player.getMainHandItem())) {
			return player.getMainHandItem();
		}
		if (isLockItem(player.getOffhandItem())) {
			return player.getOffhandItem();
		}
		return ItemStack.EMPTY;
	}

	private static boolean isLockItem(ItemStack stack) {
		return stack.is(Items.BOW) || stack.is(Items.CROSSBOW) || stack.is(Items.ENDER_PEARL) || stack.is(Items.WIND_CHARGE);
	}

	private static LivingEntity nearestTarget(Minecraft mc, LocalPlayer player) {
		double reachSqr = RANGE * RANGE;
		LivingEntity closest = null;
		double closestDistance = reachSqr;
		AABB area = player.getBoundingBox().inflate(RANGE);
		for (Entity entity : mc.level.getEntities(player, area, candidate -> candidate instanceof LivingEntity)) {
			if (!(entity instanceof LivingEntity living) || living == player || living instanceof ArmorStand) {
				continue;
			}
			if (living.isRemoved() || !living.isAlive() || living.isDeadOrDying() || living.isSpectator()) {
				continue;
			}
			if (living instanceof Player other && FriendManager.isFriend(other.getName().getString())) {
				continue;
			}
			double distance = player.distanceToSqr(living);
			if (distance > reachSqr || distance >= closestDistance) {
				continue;
			}
			closest = living;
			closestDistance = distance;
		}
		return closest;
	}

	/**
	 * Drag is applied, then gravity, then the step. That matches arrow and throwable ticks.
	 * Wind charges use inertia 0.95 and no gravity.
	 */
	private static Sample solve(Vec3 eyes, Vec3 point, float yaw, Shot shot, Vec3 shooterVelocity) {
		float bestPitch = 0.0f;
		double bestMiss = Double.MAX_VALUE;
		int bestTicks = 1;
		for (int degree = -89; degree <= 89; degree++) {
			Sample sample = simulate(eyes, point, yaw, degree, shot, shooterVelocity);
			if (sample.miss < bestMiss) {
				bestMiss = sample.miss;
				bestPitch = degree;
				bestTicks = sample.ticks;
			}
		}
		int center = (int) (bestPitch * 10.0f);
		for (int tenth = center - 10; tenth <= center + 10; tenth++) {
			float pitch = tenth / 10.0f;
			Sample sample = simulate(eyes, point, yaw, pitch, shot, shooterVelocity);
			if (sample.miss < bestMiss) {
				bestMiss = sample.miss;
				bestPitch = pitch;
				bestTicks = sample.ticks;
			}
		}
		return new Sample(bestMiss, Mth.clamp(bestPitch, -90.0f, 90.0f), Math.max(1, bestTicks));
	}

	private static Sample simulate(Vec3 eyes, Vec3 point, float yaw, float pitch, Shot shot, Vec3 shooterVelocity) {
		Vec3 velocity = Vec3.directionFromRotation(pitch, yaw).scale(shot.speed).add(shooterVelocity);
		Vec3 pos = eyes;
		double best = Double.MAX_VALUE;
		int bestStep = 1;
		for (int step = 1; step <= SIM_STEPS; step++) {
			velocity = velocity.scale(shot.drag).add(0.0, -shot.gravity, 0.0);
			pos = pos.add(velocity);
			double miss = pos.distanceToSqr(point);
			if (miss < best) {
				best = miss;
				bestStep = step;
			}
			if (pos.y < eyes.y - 48.0 && velocity.y < 0.0) {
				break;
			}
		}
		return new Sample(best, pitch, bestStep);
	}

	private record Shot(double speed, double gravity, double drag) {
	}

	private record Sample(double miss, float pitch, int ticks) {
	}
}
