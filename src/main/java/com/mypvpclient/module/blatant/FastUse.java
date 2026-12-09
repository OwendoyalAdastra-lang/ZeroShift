package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

public class FastUse extends Module {
	private final NumberSetting itemsPerTick = new NumberSetting("Items Per Tick", this, 2.0, 1.0, 5.0, 1.0);

	public FastUse() {
		super("FastUse", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Removes the 4-tick right-click cooldown on Experience Bottles, Snowballs, Eggs, and Ender Pearls.");
		addSetting(itemsPerTick);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null || mc.options == null || mc.gui.screen() != null) {
			return;
		}
		if (!mc.options.keyUse.isDown() || !isThrowItem(player.getMainHandItem())) {
			return;
		}
		int times = Math.max(1, (int) Math.round(itemsPerTick.getValue()));
		for (int i = 0; i < times; i++) {
			mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
		}
	}

	private static boolean isThrowItem(ItemStack stack) {
		return stack.is(Items.EXPERIENCE_BOTTLE)
				|| stack.is(Items.SNOWBALL)
				|| stack.is(Items.EGG)
				|| stack.is(Items.SPLASH_POTION)
				|| stack.is(Items.ENDER_PEARL);
	}
}
