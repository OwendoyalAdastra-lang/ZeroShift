package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

public class BowSpam extends Module {
	private final NumberSetting chargeTicks = new NumberSetting("Charge Ticks", this, 3.0, 2.0, 10.0, 1.0);

	public BowSpam() {
		super("BowSpam", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically releases charged bows at a configurable tick interval.");
		addSetting(chargeTicks);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null) {
			return;
		}
		if (!player.isUsingItem() || !player.getUseItem().is(Items.BOW)) {
			return;
		}
		if (player.getTicksUsingItem() < (int) chargeTicks.getValue()) {
			return;
		}
		mc.gameMode.releaseUsingItem(player);
	}
}
