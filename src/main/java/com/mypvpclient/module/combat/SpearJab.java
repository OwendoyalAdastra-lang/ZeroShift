package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.util.SpearStab;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.PiercingWeapon;
import org.lwjgl.glfw.GLFW;

/**
 * Sends the same stab a left click sends. A spear's minimum charge is full,
 * and the stab resets that timer, so this waits until the swing is ready.
 */
public class SpearJab extends Module {
	public SpearJab() {
		super("SpearJab", Category.COMBAT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Stabs with the spear you are holding when the swing is ready and someone is in reach.");
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
			return;
		}
		if (player.isUsingItem()) {
			return;
		}
		ItemStack stack = player.getMainHandItem();
		if (!(stack.get(DataComponents.PIERCING_WEAPON) instanceof PiercingWeapon piercing)) {
			return;
		}
		AttackRange reach = player.getAttackRangeWith(stack);
		if (reach == null) {
			return;
		}
		LivingEntity target = SpearItems.alongLook(player, reach.effectiveMaxRange(player));
		if (target == null || !reach.isInRange(player, target.getBoundingBox(), 0.0)) {
			return;
		}
		// Calling this early resets the attack timer, so the next real stab never charges.
		if (player.cannotAttackWithItem(stack, 0)) {
			return;
		}
		SpearStab.stab(mc.gameMode, player, stack, piercing);
	}
}
