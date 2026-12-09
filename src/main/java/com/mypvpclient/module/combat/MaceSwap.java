package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

/**
 * Swaps on the start of the client tick, before the attack key is consumed.
 * The end-of-tick hook is too late: the hit has already used the old slot.
 */
public class MaceSwap extends Module {
	private static final Set<Item> SPEARS = Set.of(
		Items.WOODEN_SPEAR,
		Items.STONE_SPEAR,
		Items.COPPER_SPEAR,
		Items.IRON_SPEAR,
		Items.GOLDEN_SPEAR,
		Items.DIAMOND_SPEAR,
		Items.NETHERITE_SPEAR
	);

	private final NumberSetting minFallDistance = new NumberSetting("Min Fall Distance", this, 1.5, 1.0, 5.0, 0.5);
	private final BooleanSetting swapBack = new BooleanSetting("Swap Back", this, true);

	private int returnSlot = -1;
	private boolean hooked;

	public MaceSwap() {
		super("MaceSwap", Category.COMBAT, GLFW.GLFW_KEY_M);
		setDescription("Swaps to Mace or Spear on real fall hits, then swaps back.");
		addSetting(minFallDistance);
		addSetting(swapBack);
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		ClientTickEvents.START_CLIENT_TICK.register(this::onStartTick);
	}

	@Override
	public void onDisable() {
		restore(Minecraft.getInstance());
	}

	private void onStartTick(Minecraft mc) {
		if (!isEnabled()) {
			restore(mc);
			return;
		}
		if (swapBack.isEnabled()) {
			restore(mc);
		}
		if (mc.player == null || mc.level == null || mc.gui.screen() != null) {
			return;
		}
		if (mc.player.fallDistance <= minFallDistance.getValue() || !mc.options.keyAttack.isDown()) {
			return;
		}
		if (!(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity living)) {
			return;
		}
		if (living == mc.player || living.isDeadOrDying()) {
			return;
		}

		Inventory inventory = mc.player.getInventory();
		int weapon = findWeapon(inventory);
		int selected = inventory.getSelectedSlot();
		if (weapon < 0 || weapon == selected) {
			return;
		}
		if (swapBack.isEnabled()) {
			returnSlot = selected;
		}
		inventory.setSelectedSlot(weapon);
	}

	private void restore(Minecraft mc) {
		if (returnSlot < 0) {
			return;
		}
		if (mc.player != null) {
			mc.player.getInventory().setSelectedSlot(returnSlot);
		}
		returnSlot = -1;
	}

	private static int findWeapon(Inventory inventory) {
		int spear = -1;
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(Items.MACE)) {
				return slot;
			}
			if (spear < 0 && SPEARS.contains(stack.getItem())) {
				spear = slot;
			}
		}
		return spear;
	}
}
