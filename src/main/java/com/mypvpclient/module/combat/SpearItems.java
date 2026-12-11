package com.mypvpclient.module.combat;

import com.mypvpclient.util.FriendManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shared hotbar and look checks for the spear modules.
 * A stab only lands along the look, out to the spear's own attack range.
 */
public final class SpearItems {
	/** Entity search length. A 512-block box pulls in every mob along the look. */
	private static final double LOOK_STEP = 24.0;

	private static final Item[] BEST_FIRST = {
		Items.NETHERITE_SPEAR,
		Items.DIAMOND_SPEAR,
		Items.IRON_SPEAR,
		Items.COPPER_SPEAR,
		Items.GOLDEN_SPEAR,
		Items.STONE_SPEAR,
		Items.WOODEN_SPEAR
	};

	private SpearItems() {
	}

	public static boolean isSpear(ItemStack stack) {
		return stack != null && !stack.isEmpty() && stack.typeHolder().is(ItemTags.SPEARS);
	}

	/** Highest tier in the hotbar, or -1. */
	static int findBestHotbar(Inventory inventory) {
		int bestRank = BEST_FIRST.length;
		int bestSlot = -1;
		for (int slot = 0; slot < 9; slot++) {
			Item item = inventory.getItem(slot).getItem();
			for (int rank = 0; rank < bestRank; rank++) {
				if (item == BEST_FIRST[rank]) {
					bestRank = rank;
					bestSlot = slot;
					break;
				}
			}
		}
		return bestSlot;
	}

	static boolean hotbarHas(Inventory inventory, Item item) {
		for (int slot = 0; slot < 9; slot++) {
			if (inventory.getItem(slot).is(item)) {
				return true;
			}
		}
		return false;
	}

	static void select(LocalPlayer player, int slot) {
		Inventory inventory = player.getInventory();
		if (slot < 0 || slot > 8 || inventory.getSelectedSlot() == slot) {
			return;
		}
		inventory.setSelectedSlot(slot);
		if (player.connection != null) {
			player.connection.send(new ServerboundSetCarriedItemPacket(slot));
		}
	}

	/**
	 * First living entity the look ray can reach, stopped by solid blocks.
	 * {@code maxDistance} is a cap in blocks. The squared distance passed to
	 * the ray is measured to that clipped end.
	 */
	public static LivingEntity alongLook(LocalPlayer player, double maxDistance) {
		if (maxDistance <= 0.0) {
			return null;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		Vec3 far = eye.add(look.scale(maxDistance));
		BlockHitResult block = player.level().clip(new ClipContext(
			eye,
			far,
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			player
		));
		double limit = maxDistance;
		if (block.getType() != HitResult.Type.MISS) {
			limit = eye.distanceTo(block.getLocation());
		}
		if (limit < 0.05) {
			return null;
		}
		double walked = 0.0;
		while (walked < limit - 1.0e-4) {
			double step = Math.min(LOOK_STEP, limit - walked);
			Vec3 start = eye.add(look.scale(walked));
			Vec3 end = eye.add(look.scale(walked + step));
			double reach = start.distanceTo(end);
			if (reach >= 0.05) {
				AABB box = new AABB(start, end).inflate(1.0);
				EntityHitResult hit = ProjectileUtil.getEntityHitResult(
					player,
					start,
					end,
					box,
					entity -> canFight(player, entity),
					reach * reach
				);
				if (hit != null && hit.getEntity() instanceof LivingEntity living) {
					return living;
				}
			}
			walked += step;
		}
		return null;
	}

	private static boolean canFight(LocalPlayer player, Entity entity) {
		if (!(entity instanceof LivingEntity living) || living == player || living instanceof ArmorStand) {
			return false;
		}
		if (living.isRemoved() || !living.isAlive() || living.isDeadOrDying() || living.isSpectator()) {
			return false;
		}
		if (!living.isPickable()) {
			return false;
		}
		if (living instanceof Player other && FriendManager.isFriend(other.getName().getString())) {
			return false;
		}
		return !AntiBot.filtering() || !AntiBot.isBot(living);
	}
}
