package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.utility.AutoTotem;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.ArmSwing;
import com.mypvpclient.util.FriendManager;
import com.mypvpclient.util.HumanClickTimer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;

/**
 * Breaks and places end crystals with line of sight and a limited turn step.
 */
public class CrystalAura extends Module {
	private static final float MAX_STEP = 32.0f;
	private static final float ALIGNED = 12.0f;

	private final NumberSetting minCps = new NumberSetting("Min CPS", this, 8.0, 4.0, 14.0, 0.5);
	private final NumberSetting maxCps = new NumberSetting("Max CPS", this, 11.0, 5.0, 16.0, 0.5);
	private final NumberSetting placeRange = new NumberSetting("Place Range", this, 4.0, 3.0, 6.5, 0.1);
	private final NumberSetting breakRange = new NumberSetting("Break Range", this, 4.0, 3.0, 6.5, 0.1);
	private final NumberSetting tickDelay = new NumberSetting("Tick Delay", this, 1.0, 0.0, 5.0, 1.0);
	private final NumberSetting clicksPerTick = new NumberSetting("Clicks Per Tick", this, 1.0, 1.0, 10.0, 1.0);
	private final BooleanSetting autoPlace = new BooleanSetting("Auto Place", this, true);
	private final HumanClickTimer clicks = new HumanClickTimer();
	private int actionCooldown;

	public CrystalAura() {
		super("CrystalAura", Category.COMBAT, GLFW.GLFW_KEY_C);
		setDescription("Places and breaks End Crystals with line-of-sight checks.");
		addSetting(minCps);
		addSetting(maxCps);
		addSetting(placeRange);
		addSetting(breakRange);
		addSetting(tickDelay);
		addSetting(clicksPerTick);
		addSetting(autoPlace);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
			return;
		}
		if (mc.player.isDeadOrDying() || mc.player.isUsingItem() || AutoTotem.isRefilling()) {
			return;
		}
		if (actionCooldown > 0) {
			actionCooldown--;
			return;
		}

		boolean zeroTick = tickDelay.getValue() <= 0.0;
		if (!zeroTick && !clicks.canClick(minCps.getValue(), maxCps.getValue())) {
			return;
		}
		int burst = Math.max(1, (int) Math.round(clicksPerTick.getValue()));
		boolean acted = false;
		EndCrystal crystal = nearestCrystal(mc);
		if (crystal != null) {
			Vec3 aim = new Vec3(crystal.getX(), crystal.getY() + 0.5, crystal.getZ());
			if (face(mc, aim)) {
				for (int i = 0; i < burst; i++) {
					ArmSwing.swing(mc.player, InteractionHand.MAIN_HAND);
					mc.gameMode.attack(mc.player, crystal);
				}
				acted = true;
			}
		}

		if (autoPlace.isEnabled() && (zeroTick || !acted)) {
			InteractionHand hand = crystalHand(mc);
			BlockPos base = hand == null ? null : nearestBase(mc);
			if (hand != null && base != null) {
				Vec3 hit = new Vec3(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
				if (face(mc, hit)) {
					for (int i = 0; i < burst; i++) {
						ArmSwing.swing(mc.player, hand);
						mc.gameMode.useItemOn(mc.player, hand, new BlockHitResult(hit, Direction.UP, base, false));
					}
					acted = true;
				}
			}
		}
		if (acted && !zeroTick) {
			actionCooldown = (int) tickDelay.getValue();
		}
	}

	private EndCrystal nearestCrystal(Minecraft mc) {
		double reach = breakRange.getValue();
		double reachSqr = reach * reach;
		AABB box = mc.player.getBoundingBox().inflate(reach);
		EndCrystal nearest = null;
		double nearestDistance = reachSqr;
		for (Entity entity : mc.level.getEntities(mc.player, box, candidate -> candidate instanceof EndCrystal)) {
			if (!(entity instanceof EndCrystal crystal) || !crystal.isAlive()) {
				continue;
			}
			double distance = mc.player.distanceToSqr(crystal);
			if (distance > nearestDistance || !mc.player.hasLineOfSight(crystal)) {
				continue;
			}
			nearest = crystal;
			nearestDistance = distance;
		}
		return nearest;
	}

	private BlockPos nearestBase(Minecraft mc) {
		double reach = placeRange.getValue();
		double reachSqr = reach * reach;
		int radius = Mth.ceil((float) reach);
		BlockPos origin = mc.player.blockPosition();
		int feetY = origin.getY() - 1;
		BlockPos best = null;
		double bestDistance = reachSqr;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dy = -radius; dy <= radius; dy++) {
				for (int dz = -radius; dz <= radius; dz++) {
					if (dx * dx + dy * dy + dz * dz > reachSqr) {
						continue;
					}
					BlockPos pos = origin.offset(dx, dy, dz);
					if (pos.getY() == feetY || !canPlace(mc, pos)) {
						continue;
					}
					Vec3 center = Vec3.atCenterOf(pos);
					double distance = mc.player.distanceToSqr(center.x, center.y, center.z);
					if (distance > bestDistance || !nearEnemy(mc, center, reachSqr) || !seesBase(mc, pos)) {
						continue;
					}
					best = pos;
					bestDistance = distance;
				}
			}
		}
		return best;
	}

	private static boolean canPlace(Minecraft mc, BlockPos pos) {
		BlockState state = mc.level.getBlockState(pos);
		if (!state.is(Blocks.OBSIDIAN) && !state.is(Blocks.BEDROCK)) {
			return false;
		}
		BlockPos above = pos.above();
		if (!mc.level.isEmptyBlock(above)) {
			return false;
		}
		AABB space = new AABB(above.getX(), above.getY(), above.getZ(), above.getX() + 1.0, above.getY() + 2.0, above.getZ() + 1.0);
		if (mc.player.getBoundingBox().intersects(space)) {
			return false;
		}
		return mc.level.getEntities((Entity) null, space, entity -> true).isEmpty();
	}

	private static boolean nearEnemy(Minecraft mc, Vec3 base, double reachSqr) {
		for (AbstractClientPlayer other : mc.level.players()) {
			if (other == mc.player || other.isDeadOrDying() || other.isSpectator()) {
				continue;
			}
			if (FriendManager.isFriend(other.getName().getString())) {
				continue;
			}
			if (other.distanceToSqr(base.x, base.y, base.z) <= reachSqr) {
				return true;
			}
		}
		return false;
	}

	private static boolean seesBase(Minecraft mc, BlockPos pos) {
		Vec3 eye = new Vec3(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
		Vec3 inside = new Vec3(pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5);
		HitResult hit = mc.level.clip(new ClipContext(eye, inside, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
		return hit instanceof BlockHitResult blockHit && blockHit.getBlockPos().equals(pos);
	}

	private static InteractionHand crystalHand(Minecraft mc) {
		if (mc.player.getMainHandItem().is(Items.END_CRYSTAL)) {
			return InteractionHand.MAIN_HAND;
		}
		if (mc.player.getOffhandItem().is(Items.END_CRYSTAL)) {
			return InteractionHand.OFF_HAND;
		}
		return null;
	}

	/**
	 * @return true when the look from the previous tick is already close enough to click
	 */
	private static boolean face(Minecraft mc, Vec3 point) {
		double dx = point.x - mc.player.getX();
		double dy = point.y - mc.player.getEyeY();
		double dz = point.z - mc.player.getZ();
		float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
		float targetPitch = (float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * (180.0 / Math.PI));
		float yawError = Math.abs(Mth.wrapDegrees(targetYaw - mc.player.getYRot()));
		float pitchError = Math.abs(Mth.wrapDegrees(targetPitch - mc.player.getXRot()));
		mc.player.setYRot(step(mc.player.getYRot(), targetYaw));
		mc.player.setXRot(Mth.clamp(step(mc.player.getXRot(), targetPitch), -90.0f, 90.0f));
		return yawError <= ALIGNED && pitchError <= ALIGNED;
	}

	private static float step(float current, float target) {
		float delta = Mth.clamp(Mth.wrapDegrees(target - current), -MAX_STEP, MAX_STEP);
		return current + delta;
	}
}
