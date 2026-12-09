package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

public class AutoTool extends Module {
	private final BooleanSetting swapBack = new BooleanSetting("Swap Back", this, true);
	private int previousSlot = -1;

	public AutoTool() {
		super("AutoTool", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically switches to the fastest tool when breaking blocks.");
		addSetting(swapBack);
	}

	@Override
	public void onDisable() {
		restore(Minecraft.getInstance());
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gameMode == null) {
			return;
		}
		if (!mc.gameMode.isDestroying() || mc.gui.screen() != null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			if (swapBack.isEnabled()) {
				restore(mc);
			} else {
				previousSlot = -1;
			}
			return;
		}

		BlockState state = mc.level.getBlockState(hit.getBlockPos());
		Inventory inventory = mc.player.getInventory();
		int selected = inventory.getSelectedSlot();
		int best = selected;
		float bestSpeed = inventory.getItem(selected).getDestroySpeed(state);
		for (int slot = 0; slot < 9; slot++) {
			float speed = inventory.getItem(slot).getDestroySpeed(state);
			if (speed > bestSpeed) {
				bestSpeed = speed;
				best = slot;
			}
		}
		if (best == selected) {
			return;
		}
		if (swapBack.isEnabled() && previousSlot < 0) {
			previousSlot = selected;
		}
		inventory.setSelectedSlot(best);
	}

	private void restore(Minecraft mc) {
		if (previousSlot < 0) {
			return;
		}
		if (mc.player != null) {
			mc.player.getInventory().setSelectedSlot(previousSlot);
		}
		previousSlot = -1;
	}
}
