package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.blatant.MultiTask;
import com.mypvpclient.module.blatant.NoCooldown;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.ArmSwing;
import com.mypvpclient.util.FriendManager;
import com.mypvpclient.util.HumanClickTimer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

public class TriggerBot extends Module {
	private static final float COOLDOWN_READY = 0.92f;

	private final NumberSetting minCps = new NumberSetting("Min CPS", this, 9.0, 5.0, 100.0, 1.0);
	private final NumberSetting maxCps = new NumberSetting("Max CPS", this, 13.0, 6.0, 100.0, 1.0);
	private final NumberSetting reach = new NumberSetting("Reach", this, 3.0, 2.5, 3.5, 0.1);
	private final BooleanSetting requireCooldown = new BooleanSetting("Require Cooldown", this, true);
	private final HumanClickTimer clicks = new HumanClickTimer();

	public TriggerBot() {
		super("TriggerBot", Category.COMBAT, GLFW.GLFW_KEY_R);
		setDescription("Attacks entities in crosshair with humanized CPS & cooldown.");
		addSetting(minCps);
		addSetting(maxCps);
		addSetting(reach);
		addSetting(requireCooldown);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
			return;
		}
		if (mc.player.isUsingItem() && !MultiTask.isActive()) {
			return;
		}
		if (!(mc.hitResult instanceof EntityHitResult hit)) {
			return;
		}

		Entity target = hit.getEntity();
		if (!(target instanceof LivingEntity living) || living == mc.player || living.isDeadOrDying()) {
			return;
		}
		if (living instanceof Player player && FriendManager.isFriend(player.getName().getString())) {
			return;
		}
		if (AntiBot.filtering() && AntiBot.isBot(living)) {
			return;
		}
		if (mc.player.distanceTo(living) > reach.getValue()) {
			return;
		}
		// Yarn name on older versions: getAttackCooldownProgress. 26.2 uses getAttackStrengthScale.
		// NoCooldown's attack bypass skips this so the CPS timer is the only wait.
		double low = Math.min(minCps.getValue(), maxCps.getValue());
		double high = Math.max(minCps.getValue(), maxCps.getValue());
		double effective = (low + high) / 2.0;
		boolean cooldownOpen = !requireCooldown.isEnabled() || NoCooldown.isAttackCooldownBypassActive();
		if (effective > 20.0 && cooldownOpen) {
			int hits = Math.max(1, (int) Math.round(effective / 20.0));
			for (int i = 0; i < hits; i++) {
				if (!living.isAlive() || living.isRemoved()) {
					break;
				}
				mc.gameMode.attack(mc.player, living);
				ArmSwing.swing(mc.player, InteractionHand.MAIN_HAND);
			}
			return;
		}
		if (requireCooldown.isEnabled()
				&& !NoCooldown.isAttackCooldownBypassActive()
				&& mc.player.getAttackStrengthScale(0.5f) < COOLDOWN_READY) {
			return;
		}
		if (!clicks.canClick(low, high)) {
			return;
		}

		mc.gameMode.attack(mc.player, living);
		ArmSwing.swing(mc.player, InteractionHand.MAIN_HAND);
	}
}
