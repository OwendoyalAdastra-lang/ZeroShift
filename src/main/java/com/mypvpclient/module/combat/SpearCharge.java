package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import org.lwjgl.glfw.GLFW;

/**
 * Holds use so the spear's charge stays open while you sprint at someone.
 * The bonus hit is the server reading your real speed. This does not add velocity.
 */
public class SpearCharge extends Module {
	private final BooleanSetting onlyWhileSprinting = new BooleanSetting("Only While Sprinting", this, true);

	private boolean charging;

	public SpearCharge() {
		super("SpearCharge", Category.COMBAT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Holds a spear charge while you sprint at a target. Damage still comes from your real speed.");
		addSetting(onlyWhileSprinting);
	}

	@Override
	public void onDisable() {
		release(Minecraft.getInstance());
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
			release(mc);
			return;
		}
		ItemStack stack = player.getMainHandItem();
		if (!SpearItems.isSpear(stack)) {
			release(mc);
			return;
		}
		if (onlyWhileSprinting.isEnabled() && !player.isSprinting()) {
			release(mc);
			return;
		}
		AttackRange reach = player.getAttackRangeWith(stack);
		LivingEntity target = reach == null
			? null
			: SpearItems.alongLook(player, reach.effectiveMaxRange(player));
		if (target == null || !reach.isInRange(player, target.getBoundingBox(), 0.0)) {
			release(mc);
			return;
		}
		if (player.isUsingItem()) {
			if (SpearItems.isSpear(player.getUseItem())) {
				charging = true;
			}
			return;
		}
		mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
		charging = true;
	}

	private void release(Minecraft mc) {
		if (!charging) {
			return;
		}
		charging = false;
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null || !player.isUsingItem()) {
			return;
		}
		if (!SpearItems.isSpear(player.getUseItem())) {
			return;
		}
		mc.gameMode.releaseUsingItem(player);
	}
}
