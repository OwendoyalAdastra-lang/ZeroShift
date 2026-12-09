package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

/**
 * A real jump, not a position packet. Vanilla only counts a critical once
 * {@code fallDistance > 0} and the player is not sprinting, so this hops at the
 * start of the tick and drops sprint before the attack key is consumed.
 */
public class Criticals extends Module {
	private static final float COOLDOWN_READY = 0.92f;

	private boolean hooked;

	public Criticals() {
		super("Criticals", Category.COMBAT, GLFW.GLFW_KEY_Z);
		setDescription("Triggers a tiny legit hop on attack for critical hits.");
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		ClientTickEvents.START_CLIENT_TICK.register(this::onStartTick);
	}

	private void onStartTick(Minecraft mc) {
		if (!isEnabled() || mc.player == null || mc.level == null || mc.gui.screen() != null) {
			return;
		}
		if (mc.player.isInWater() || mc.player.isInLava() || !mc.options.keyAttack.isDown()) {
			return;
		}
		if (!(mc.hitResult instanceof EntityHitResult hit)) {
			return;
		}
		if (!(hit.getEntity() instanceof LivingEntity living) || living == mc.player || living.isDeadOrDying()) {
			return;
		}
		// Sprint attacks cannot crit. Clear it before handleKeybinds reads the key.
		mc.player.setSprinting(false);
		if (!mc.player.onGround() || mc.player.getAttackStrengthScale(0.5f) < COOLDOWN_READY) {
			return;
		}
		mc.player.jumpFromGround();
	}
}
