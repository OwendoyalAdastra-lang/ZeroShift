package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class NoFall extends Module {
	private final BooleanSetting waterClutch = new BooleanSetting("Water Clutch Mode", this, true);
	private int previousSlot = -1;
	private float savedPitch;
	private int pickupIn;
	private boolean clutching;

	public NoFall() {
		super("NoFall", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Prevents fall damage via water bucket clutch or ground packets.");
		addSetting(waterClutch);
	}

	@Override
	public void onDisable() {
		abortClutch(Minecraft.getInstance());
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gameMode == null) {
			return;
		}
		if (!waterClutch.isEnabled()) {
			abortClutch(mc);
			if (!mc.player.onGround() && mc.player.fallDistance > 3.5 && mc.player.connection != null) {
				mc.player.connection.send(new ServerboundMovePlayerPacket.StatusOnly(true, false));
			}
			return;
		}
		if (clutching) {
			finishClutch(mc);
			return;
		}
		if (mc.player.onGround() || mc.player.fallDistance <= 3.5 || mc.player.isInWater() || mc.player.getAbilities().flying || mc.player.isFallFlying()) {
			return;
		}
		double ground = distanceToGround(mc);
		if (ground < 0.6 || ground > 2.0) {
			return;
		}
		int bucket = findBucket(mc.player.getInventory());
		if (bucket < 0) {
			return;
		}
		savedPitch = mc.player.getXRot();
		previousSlot = mc.player.getInventory().getSelectedSlot();
		mc.player.getInventory().setSelectedSlot(bucket);
		lookDown(mc);
		mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
		clutching = true;
		pickupIn = 3;
	}

	private void finishClutch(Minecraft mc) {
		lookDown(mc);
		pickupIn--;
		if (pickupIn > 0) {
			return;
		}
		mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
		if (previousSlot >= 0) {
			mc.player.getInventory().setSelectedSlot(previousSlot);
		}
		mc.player.setXRot(savedPitch);
		previousSlot = -1;
		clutching = false;
	}

	private void abortClutch(Minecraft mc) {
		if (!clutching && previousSlot < 0) {
			return;
		}
		if (mc.player != null) {
			if (previousSlot >= 0) {
				mc.player.getInventory().setSelectedSlot(previousSlot);
			}
			if (clutching) {
				mc.player.setXRot(savedPitch);
			}
		}
		previousSlot = -1;
		pickupIn = 0;
		clutching = false;
	}

	private static void lookDown(Minecraft mc) {
		mc.player.setXRot(88.0f);
		if (mc.player.connection != null) {
			mc.player.connection.send(new ServerboundMovePlayerPacket.Rot(
				mc.player.getYRot(),
				88.0f,
				mc.player.onGround(),
				mc.player.horizontalCollision
			));
		}
	}

	private static double distanceToGround(Minecraft mc) {
		Vec3 feet = mc.player.position();
		Vec3 end = feet.add(0.0, -5.0, 0.0);
		BlockHitResult hit = mc.level.clip(new ClipContext(feet, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() != HitResult.Type.BLOCK) {
			return -1.0;
		}
		return feet.y - hit.getLocation().y;
	}

	private static int findBucket(Inventory inventory) {
		for (int slot = 0; slot < 9; slot++) {
			if (inventory.getItem(slot).getItem() == Items.WATER_BUCKET) {
				return slot;
			}
		}
		return -1;
	}
}
