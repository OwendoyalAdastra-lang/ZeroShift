package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.combat.AntiBot;
import com.mypvpclient.module.utility.AutoTotem;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.ArmSwing;
import com.mypvpclient.util.FriendManager;
import com.mypvpclient.util.RotationManager;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class CrystalSpam extends Module {
	private static final double CRYSTAL_POWER = 6.0;

	private final NumberSetting range = new NumberSetting("Range", this, 5.5, 3.5, 6.5, 0.25);
	private final NumberSetting actionsPerTick = new NumberSetting("Actions Per Tick", this, 2.0, 1.0, 20.0, 1.0);
	private final NumberSetting minTargetDamage = new NumberSetting("Min Target Damage", this, 6.0, 2.0, 16.0, 1.0);
	private final NumberSetting maxSelfDamage = new NumberSetting("Max Self Damage", this, 8.0, 2.0, 18.0, 1.0);
	private final BooleanSetting predictBreak = new BooleanSetting("Predict Break", this, true);
	private final BooleanSetting autoObsidian = new BooleanSetting("Auto Obsidian", this, true);
	private boolean looked;
	private int nextPredictedId;

	public CrystalSpam() {
		super("CrystalSpam", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("High-speed multi-action End Crystal spammer with predicted ID breaking and auto-obsidian.");
		addSetting(range);
		addSetting(actionsPerTick);
		addSetting(minTargetDamage);
		addSetting(maxSelfDamage);
		addSetting(predictBreak);
		addSetting(autoObsidian);
	}

	@Override
	public void onDisable() {
		RotationManager.clearRotation();
	}

	@Override
	public void onPreTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gameMode == null || player.isDeadOrDying()) {
			return;
		}
		if (player.isUsingItem() && !MultiTask.isActive()) {
			return;
		}
		if (AutoTotem.isRefilling()) {
			return;
		}
		LivingEntity target = nearestTarget(mc, player);
		if (target == null) {
			return;
		}

		float savedYaw = player.getYRot();
		float savedPitch = player.getXRot();
		looked = false;
		nextPredictedId = maxEntityId(mc, player) + 1;
		Set<Integer> broken = new HashSet<>();
		Set<BlockPos> used = new HashSet<>();
		try {
			int actions = (int) actionsPerTick.getValue();
			for (int i = 0; i < actions; i++) {
				boolean didBreak = breakCrystal(mc, player, target, broken);
				boolean didPlace = placeCrystal(mc, player, target, broken, used);
				if (!didBreak && !didPlace) {
					break;
				}
			}
		} finally {
			if (looked) {
				player.setYRot(savedYaw);
				player.setXRot(savedPitch);
				// Clear before the restore packet so ConnectionMixin does not rewrite it.
				RotationManager.clearRotation();
				if (player.connection != null) {
					player.connection.send(new ServerboundMovePlayerPacket.Rot(
							savedYaw, savedPitch, player.onGround(), player.horizontalCollision));
				}
			}
		}
	}

	private boolean breakCrystal(Minecraft mc, LocalPlayer player, LivingEntity target, Set<Integer> broken) {
		EndCrystal crystal = bestCrystal(mc, player, target, broken);
		if (crystal == null) {
			return false;
		}
		look(player, new Vec3(crystal.getX(), crystal.getY(), crystal.getZ()));
		mc.gameMode.attack(player, crystal);
		ArmSwing.swing(player, InteractionHand.MAIN_HAND);
		broken.add(crystal.getId());
		return true;
	}

	private boolean placeCrystal(Minecraft mc, LocalPlayer player, LivingEntity target, Set<Integer> broken, Set<BlockPos> used) {
		BlockPos base = bestBase(mc, player, target, broken, used);
		boolean freshObsidian = false;
		if (base == null && autoObsidian.isEnabled() && hasCrystal(player)) {
			BlockPos spot = bestObsidianSpot(mc, player, target, broken, used);
			if (spot != null && placeObsidian(mc, player, spot)) {
				base = spot;
				freshObsidian = !isCrystalBase(mc, spot);
			}
		}
		if (base == null) {
			return false;
		}
		Vec3 hit = crystalPoint(base);
		if (!withinReach(player, hit)) {
			used.add(base);
			return false;
		}
		InteractionHand hand = crystalHand(player);
		if (hand == null) {
			return false;
		}
		look(player, hit);
		InteractionResult result = mc.gameMode.useItemOn(player, hand, new BlockHitResult(hit, Direction.UP, base, false));
		used.add(base);
		// A same-tick obsidian place can still be air locally. useItemOn sends the packet either way.
		boolean placed = result.consumesAction() || freshObsidian;
		if (!placed) {
			return false;
		}
		ArmSwing.swing(player, hand);
		if (predictBreak.isEnabled() && player.connection != null) {
			// 26.2 ServerboundInteractPacket is interact-at. Detonate with the attack packet.
			player.connection.send(new ServerboundAttackPacket(nextPredictedId));
			nextPredictedId++;
		}
		return true;
	}

	private boolean placeObsidian(Minecraft mc, LocalPlayer player, BlockPos pos) {
		int slot = findHotbar(player.getInventory(), Items.OBSIDIAN);
		if (slot < 0) {
			return false;
		}
		double reachSqr = range.getValue() * range.getValue();
		Vec3 eyes = player.getEyePosition();
		Direction face = null;
		BlockPos neighbor = null;
		Vec3 hit = null;
		for (Direction towardAir : Direction.values()) {
			BlockPos supportPos = pos.relative(towardAir);
			BlockState support = mc.level.getBlockState(supportPos);
			if (support.isAir() || support.canBeReplaced()) {
				continue;
			}
			Direction clicked = towardAir.getOpposite();
			Vec3 point = Vec3.atCenterOf(supportPos).add(clicked.getStepX() * 0.5, clicked.getStepY() * 0.5, clicked.getStepZ() * 0.5);
			if (eyes.distanceToSqr(point) > reachSqr) {
				continue;
			}
			face = clicked;
			neighbor = supportPos;
			hit = point;
			break;
		}
		if (face == null) {
			return false;
		}
		player.getInventory().setSelectedSlot(slot);
		look(player, hit);
		mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, neighbor, false));
		ArmSwing.swing(player, InteractionHand.MAIN_HAND);
		return true;
	}

	private EndCrystal bestCrystal(Minecraft mc, LocalPlayer player, LivingEntity target, Set<Integer> broken) {
		double reach = range.getValue();
		EndCrystal best = null;
		double bestDamage = 0.0;
		double bestDistance = Double.MAX_VALUE;
		AABB area = player.getBoundingBox().inflate(reach);
		for (Entity entity : mc.level.getEntities(player, area, candidate -> candidate instanceof EndCrystal)) {
			if (!(entity instanceof EndCrystal crystal) || !crystal.isAlive() || crystal.isRemoved()) {
				continue;
			}
			if (broken.contains(crystal.getId()) || player.distanceTo(crystal) > reach) {
				continue;
			}
			Vec3 origin = new Vec3(crystal.getX(), crystal.getY(), crystal.getZ());
			double dealt = blastDamage(target, origin);
			if (dealt < minTargetDamage.getValue() || !survives(player, origin)) {
				continue;
			}
			double distance = player.distanceToSqr(crystal);
			if (best == null || dealt > bestDamage || (dealt == bestDamage && distance < bestDistance)) {
				best = crystal;
				bestDamage = dealt;
				bestDistance = distance;
			}
		}
		return best;
	}

	private BlockPos bestBase(Minecraft mc, LocalPlayer player, LivingEntity target, Set<Integer> broken, Set<BlockPos> used) {
		double reach = range.getValue();
		int radius = Mth.ceil((float) reach) + 1;
		BlockPos origin = player.blockPosition();
		BlockPos best = null;
		double bestDamage = 0.0;
		double bestDistance = Double.MAX_VALUE;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dy = -radius; dy <= radius; dy++) {
				for (int dz = -radius; dz <= radius; dz++) {
					BlockPos pos = origin.offset(dx, dy, dz);
					if (used.contains(pos) || !isCrystalBase(mc, pos) || !crystalSpaceClear(mc, player, pos, broken)) {
						continue;
					}
					Vec3 point = crystalPoint(pos);
					if (!withinReach(player, point)) {
						continue;
					}
					double dealt = blastDamage(target, point);
					if (dealt < minTargetDamage.getValue() || !survives(player, point)) {
						continue;
					}
					double distance = player.getEyePosition().distanceToSqr(point);
					if (best == null || dealt > bestDamage || (dealt == bestDamage && distance < bestDistance)) {
						best = pos;
						bestDamage = dealt;
						bestDistance = distance;
					}
				}
			}
		}
		return best;
	}

	private BlockPos bestObsidianSpot(Minecraft mc, LocalPlayer player, LivingEntity target, Set<Integer> broken, Set<BlockPos> used) {
		BlockPos feet = target.blockPosition();
		BlockPos best = null;
		double bestDamage = 0.0;
		double bestDistance = Double.MAX_VALUE;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos pos = feet.offset(dx, dy, dz);
					if (used.contains(pos)) {
						continue;
					}
					BlockState state = mc.level.getBlockState(pos);
					if (!state.canBeReplaced() || !crystalSpaceClear(mc, player, pos, broken)) {
						continue;
					}
					AABB blockBox = new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0);
					if (player.getBoundingBox().intersects(blockBox)) {
						continue;
					}
					Vec3 point = crystalPoint(pos);
					if (!withinReach(player, point) || !hasSupport(mc, player, pos)) {
						continue;
					}
					double dealt = blastDamage(target, point);
					if (dealt < minTargetDamage.getValue() || !survives(player, point)) {
						continue;
					}
					double distance = player.getEyePosition().distanceToSqr(point);
					if (best == null || dealt > bestDamage || (dealt == bestDamage && distance < bestDistance)) {
						best = pos;
						bestDamage = dealt;
						bestDistance = distance;
					}
				}
			}
		}
		return best;
	}

	private LivingEntity nearestTarget(Minecraft mc, LocalPlayer player) {
		double reach = range.getValue() + 2.0;
		double reachSqr = reach * reach;
		LivingEntity best = null;
		double bestDistance = reachSqr;
		AABB area = player.getBoundingBox().inflate(reach);
		for (Entity entity : mc.level.getEntities(player, area, candidate -> candidate instanceof LivingEntity)) {
			if (!(entity instanceof LivingEntity living) || living == player || living instanceof ArmorStand) {
				continue;
			}
			if (living.isRemoved() || !living.isAlive() || living.isDeadOrDying() || living.isSpectator() || living.level() != mc.level) {
				continue;
			}
			if (AntiBot.filtering() && AntiBot.isBot(living)) {
				continue;
			}
			if (living instanceof Player other && FriendManager.isFriend(other.getName().getString())) {
				continue;
			}
			double distance = player.distanceToSqr(living);
			if (distance <= bestDistance) {
				best = living;
				bestDistance = distance;
			}
		}
		return best;
	}

	private boolean crystalSpaceClear(Minecraft mc, LocalPlayer player, BlockPos base, Set<Integer> broken) {
		BlockPos above = base.above();
		if (!mc.level.isEmptyBlock(above)) {
			return false;
		}
		AABB space = new AABB(above.getX(), above.getY(), above.getZ(), above.getX() + 1.0, above.getY() + 2.0, above.getZ() + 1.0);
		if (player.getBoundingBox().intersects(space)) {
			return false;
		}
		return mc.level.getEntities((Entity) null, space, entity ->
				!(entity instanceof EndCrystal crystal && broken.contains(crystal.getId()))).isEmpty();
	}

	private boolean survives(LocalPlayer player, Vec3 origin) {
		double self = blastDamage(player, origin);
		if (self > maxSelfDamage.getValue()) {
			return false;
		}
		return self < player.getHealth() + player.getAbsorptionAmount();
	}

	private static boolean isCrystalBase(Minecraft mc, BlockPos pos) {
		BlockState state = mc.level.getBlockState(pos);
		return state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK);
	}

	private boolean hasSupport(Minecraft mc, LocalPlayer player, BlockPos pos) {
		double reachSqr = range.getValue() * range.getValue();
		Vec3 eyes = player.getEyePosition();
		for (Direction towardAir : Direction.values()) {
			BlockPos supportPos = pos.relative(towardAir);
			BlockState support = mc.level.getBlockState(supportPos);
			if (support.isAir() || support.canBeReplaced()) {
				continue;
			}
			Direction clicked = towardAir.getOpposite();
			Vec3 point = Vec3.atCenterOf(supportPos).add(clicked.getStepX() * 0.5, clicked.getStepY() * 0.5, clicked.getStepZ() * 0.5);
			if (eyes.distanceToSqr(point) <= reachSqr) {
				return true;
			}
		}
		return false;
	}

	private boolean withinReach(LocalPlayer player, Vec3 point) {
		double reach = range.getValue();
		return player.getEyePosition().distanceToSqr(point) <= reach * reach;
	}

	private static Vec3 crystalPoint(BlockPos base) {
		return new Vec3(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
	}

	/**
	 * Power-6 explosion with full exposure, then armor and toughness. No blast protection.
	 */
	private static double blastDamage(LivingEntity victim, Vec3 origin) {
		double scaled = Math.sqrt(victim.distanceToSqr(origin)) / (CRYSTAL_POWER * 2.0);
		if (scaled > 1.0) {
			return 0.0;
		}
		double impact = 1.0 - scaled;
		double raw = (impact * impact + impact) / 2.0 * 7.0 * CRYSTAL_POWER + 1.0;
		double armor = victim.getArmorValue();
		double toughness = victim.getAttribute(Attributes.ARMOR_TOUGHNESS) == null
				? 0.0
				: victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
		double scale = 2.0 + toughness / 4.0;
		double absorbed = Mth.clamp(armor - raw / scale, armor * 0.2, 20.0);
		return raw * (1.0 - absorbed / 25.0);
	}

	private static boolean hasCrystal(LocalPlayer player) {
		if (player.getOffhandItem().is(Items.END_CRYSTAL)) {
			return true;
		}
		return findHotbar(player.getInventory(), Items.END_CRYSTAL) >= 0;
	}

	private static InteractionHand crystalHand(LocalPlayer player) {
		if (player.getMainHandItem().is(Items.END_CRYSTAL)) {
			return InteractionHand.MAIN_HAND;
		}
		if (player.getOffhandItem().is(Items.END_CRYSTAL)) {
			return InteractionHand.OFF_HAND;
		}
		int slot = findHotbar(player.getInventory(), Items.END_CRYSTAL);
		if (slot < 0) {
			return null;
		}
		player.getInventory().setSelectedSlot(slot);
		return InteractionHand.MAIN_HAND;
	}

	private static int findHotbar(Inventory inventory, Item item) {
		for (int slot = 0; slot < 9; slot++) {
			if (inventory.getItem(slot).is(item)) {
				return slot;
			}
		}
		return -1;
	}

	private static int maxEntityId(Minecraft mc, LocalPlayer player) {
		int max = player.getId();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity.getId() > max) {
				max = entity.getId();
			}
		}
		return max;
	}

	private void look(LocalPlayer player, Vec3 point) {
		Vec3 eyes = player.getEyePosition();
		double dx = point.x - eyes.x;
		double dy = point.y - eyes.y;
		double dz = point.z - eyes.z;
		float yaw = (float) Math.toDegrees(Mth.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		pitch = Mth.clamp(pitch, -90.0f, 90.0f);
		// useItemOn copies the live look, so the camera matches for that send only.
		player.setYRot(yaw);
		player.setXRot(pitch);
		RotationManager.setSilentRotation(yaw, pitch);
		if (player.connection != null) {
			player.connection.send(new ServerboundMovePlayerPacket.Rot(
					yaw, pitch, player.onGround(), player.horizontalCollision));
		}
		looked = true;
	}
}
