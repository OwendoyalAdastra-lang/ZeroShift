package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.ArmSwing;
import com.mypvpclient.util.FriendManager;
import com.mypvpclient.util.HumanClickTimer;
import com.mypvpclient.util.RotationManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class KillAura extends Module {
	private final NumberSetting range = new NumberSetting("Range", this, 4.2, 3.0, 6.5, 0.1);
	private final NumberSetting cps = new NumberSetting("CPS", this, 12.0, 6.0, 100.0, 1.0);
	private final NumberSetting multiTarget = new NumberSetting("Multi-Target", this, 1.0, 1.0, 5.0, 1.0);
	private final BooleanSetting silentRotate = new BooleanSetting("Silent Rotate", this, true);
	private final HumanClickTimer clicks = new HumanClickTimer();
	private LivingEntity currentTarget;

	public KillAura() {
		super("KillAura", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically attacks nearby targets around you with silent rotations.");
		addSetting(range);
		addSetting(cps);
		addSetting(multiTarget);
		addSetting(silentRotate);
	}

	@Override
	public void onDisable() {
		currentTarget = null;
		RotationManager.clear();
	}

	public void clearTarget() {
		currentTarget = null;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
			currentTarget = null;
			return;
		}
		if (mc.player.isUsingItem() && !MultiTask.isActive()) {
			return;
		}
		List<LivingEntity> targets = collectTargets(mc, (int) multiTarget.getValue());
		LivingEntity target = targets.isEmpty() ? null : targets.get(0);
		currentTarget = target;
		if (target == null) {
			return;
		}

		Vec3 eyes = mc.player.getEyePosition();
		Vec3 point = target.getEyePosition();
		double dx = point.x - eyes.x;
		double dy = point.y - eyes.y;
		double dz = point.z - eyes.z;
		float yaw = (float) Math.toDegrees(Mth.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		pitch = Mth.clamp(pitch, -90.0f, 90.0f);

		float realYaw = mc.player.getYRot();
		float realPitch = mc.player.getXRot();
		boolean silent = silentRotate.isEnabled();
		if (!silent) {
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
		}
		RotationManager.set(yaw, pitch);

		double rate = cps.getValue();
		int hits = 1;
		if (rate > 20.0) {
			hits = Math.max(1, (int) Math.round(rate / 20.0));
		} else if (!clicks.canClick(rate, rate)) {
			return;
		}
		if (mc.player.connection != null) {
			mc.player.connection.send(new ServerboundMovePlayerPacket.Rot(yaw, pitch, mc.player.onGround(), mc.player.horizontalCollision));
		}
		for (int hit = 0; hit < hits; hit++) {
			for (int i = 0; i < targets.size(); i++) {
				mc.gameMode.attack(mc.player, targets.get(i));
			}
			ArmSwing.swing(mc.player, InteractionHand.MAIN_HAND);
		}
		if (silent && mc.player.connection != null) {
			mc.player.connection.send(new ServerboundMovePlayerPacket.Rot(realYaw, realPitch, mc.player.onGround(), mc.player.horizontalCollision));
		}
	}

	public LivingEntity target() {
		Minecraft mc = Minecraft.getInstance();
		if (!isEnabled() || mc.player == null || mc.level == null) {
			currentTarget = null;
			return null;
		}
		if (!stillHere(mc, currentTarget)) {
			currentTarget = nearest(mc);
		}
		return currentTarget;
	}

	private LivingEntity nearest(Minecraft mc) {
		List<LivingEntity> found = collectTargets(mc, 1);
		return found.isEmpty() ? null : found.get(0);
	}

	private List<LivingEntity> collectTargets(Minecraft mc, int limit) {
		int count = Math.max(1, limit);
		double reach = range.getValue();
		double reachSqr = reach * reach;
		AABB area = mc.player.getBoundingBox().inflate(reach);
		ArrayList<LivingEntity> found = new ArrayList<>();
		for (Entity entity : mc.level.getEntities(mc.player, area, candidate -> candidate instanceof LivingEntity)) {
			if (!(entity instanceof LivingEntity living) || living instanceof ArmorStand) {
				continue;
			}
			if (!stillHere(mc, living) || living.isSpectator()) {
				continue;
			}
			if (living instanceof Player player && FriendManager.isFriend(player.getName().getString())) {
				continue;
			}
			if (mc.player.distanceToSqr(living) <= reachSqr) {
				found.add(living);
			}
		}
		if (found.size() > 1) {
			found.sort((left, right) -> Double.compare(mc.player.distanceToSqr(left), mc.player.distanceToSqr(right)));
		}
		if (found.size() > count) {
			found.subList(count, found.size()).clear();
		}
		return found;
	}

	private static boolean stillHere(Minecraft mc, LivingEntity living) {
		return living != null
				&& !living.isRemoved()
				&& living.isAlive()
				&& !living.isDeadOrDying()
				&& living.level() == mc.level;
	}
}
