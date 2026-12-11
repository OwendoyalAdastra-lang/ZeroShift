package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.combat.AntiBot;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.ArmSwing;
import com.mypvpclient.util.FriendManager;
import com.mypvpclient.util.RotationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class MaceAura extends Module {
	private final NumberSetting range = new NumberSetting("Range", this, 5.5, 3.5, 6.5, 0.25);
	private final NumberSetting minFall = new NumberSetting("Min Fall", this, 2.5, 1.5, 6.0, 0.5);
	private final BooleanSetting useWindCharge = new BooleanSetting("Use Wind Charge", this, true);

	public MaceAura() {
		super("MaceAura", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Auto-launches with Wind Charges and slams targets from mid-air with a Mace.");
		addSetting(range);
		addSetting(minFall);
		addSetting(useWindCharge);
	}

	@Override
	public void onDisable() {
		RotationManager.clearRotation();
	}

	@Override
	public void onPreTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
			return;
		}
		LivingEntity target = nearest(mc, player);
		if (target == null) {
			return;
		}
		Inventory inventory = player.getInventory();
		int maceSlot = MaceSpoof.findHotbar(inventory, Items.MACE);
		if (maceSlot < 0) {
			return;
		}
		if (useWindCharge.isEnabled()
				&& player.onGround()
				&& player.fallDistance == 0.0) {
			int windSlot = MaceSpoof.findHotbar(inventory, Items.WIND_CHARGE);
			ItemStack wind = windSlot >= 0 ? inventory.getItem(windSlot) : ItemStack.EMPTY;
			if (windSlot >= 0 && !player.getCooldowns().isOnCooldown(wind)) {
				launch(mc, player, inventory, windSlot, maceSlot);
				return;
			}
		}
		if (!player.onGround()
				&& player.fallDistance >= minFall.getValue()
				&& player.distanceTo(target) <= range.getValue()) {
			slam(mc, player, inventory, maceSlot, target);
		}
	}

	private void launch(Minecraft mc, LocalPlayer player, Inventory inventory, int windSlot, int maceSlot) {
		float yaw = player.getYRot();
		float pitch = player.getXRot();
		// Use-item packets copy the entity look. Set it only for that send, then put the camera back.
		player.setYRot(yaw);
		player.setXRot(89.0f);
		try {
			sendLook(player, yaw, 89.0f);
			inventory.setSelectedSlot(windSlot);
			mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
			inventory.setSelectedSlot(maceSlot);
		} finally {
			player.setYRot(yaw);
			player.setXRot(pitch);
			restoreLook(player, yaw, pitch);
		}
	}

	private void slam(Minecraft mc, LocalPlayer player, Inventory inventory, int maceSlot, LivingEntity target) {
		float yaw = player.getYRot();
		float pitch = player.getXRot();
		float[] aim = aimAt(player, target.getBoundingBox().getCenter());
		try {
			sendLook(player, aim[0], aim[1]);
			inventory.setSelectedSlot(maceSlot);
			mc.gameMode.attack(player, target);
			ArmSwing.swing(player, InteractionHand.MAIN_HAND);
		} finally {
			restoreLook(player, yaw, pitch);
		}
	}

	private static void sendLook(LocalPlayer player, float yaw, float pitch) {
		RotationManager.setSilentRotation(yaw, pitch);
		if (player.connection != null) {
			player.connection.send(new ServerboundMovePlayerPacket.Rot(
					yaw, pitch, player.onGround(), player.horizontalCollision));
		}
	}

	private static void restoreLook(LocalPlayer player, float yaw, float pitch) {
		RotationManager.clearRotation();
		if (player.connection != null) {
			player.connection.send(new ServerboundMovePlayerPacket.Rot(
					yaw, pitch, player.onGround(), player.horizontalCollision));
		}
	}

	private static float[] aimAt(LocalPlayer player, Vec3 point) {
		Vec3 eyes = player.getEyePosition();
		double dx = point.x - eyes.x;
		double dy = point.y - eyes.y;
		double dz = point.z - eyes.z;
		float yaw = (float) Math.toDegrees(Mth.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		return new float[] { yaw, Mth.clamp(pitch, -90.0f, 90.0f) };
	}

	private LivingEntity nearest(Minecraft mc, LocalPlayer player) {
		double reach = range.getValue();
		double reachSqr = reach * reach;
		LivingEntity best = null;
		double bestDistance = Double.MAX_VALUE;
		AABB area = player.getBoundingBox().inflate(reach);
		for (Entity entity : mc.level.getEntities(player, area, candidate -> candidate instanceof LivingEntity)) {
			if (!(entity instanceof LivingEntity living) || living == player || living instanceof ArmorStand) {
				continue;
			}
			if (living.isRemoved() || !living.isAlive() || living.isDeadOrDying() || living.isSpectator()) {
				continue;
			}
			if (living.level() != mc.level) {
				continue;
			}
			if (living instanceof Player other && FriendManager.isFriend(other.getName().getString())) {
				continue;
			}
			if (AntiBot.filtering() && AntiBot.isBot(living)) {
				continue;
			}
			double distance = player.distanceToSqr(living);
			if (distance <= reachSqr && distance < bestDistance) {
				bestDistance = distance;
				best = living;
			}
		}
		return best;
	}
}
