package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.HumanClickTimer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;

/**
 * 26.2 {@code ContainerScreen} is the chest menu. Shift-click is
 * {@code handleContainerInput} with {@link ContainerInput#QUICK_MOVE}.
 */
public class ChestStealer extends Module {
	private final NumberSetting minCps = new NumberSetting("Min CPS", this, 8.0, 5.0, 15.0, 0.5);
	private final NumberSetting maxCps = new NumberSetting("Max CPS", this, 12.0, 6.0, 18.0, 0.5);
	private final NumberSetting delay = new NumberSetting("Delay", this, 80.0, 0.0, 500.0, 10.0);
	private final HumanClickTimer clicks = new HumanClickTimer();
	private long lastClickNanos;

	public ChestStealer() {
		super("ChestStealer", Category.UTILITY, GLFW.GLFW_KEY_Y);
		setDescription("Loots open chests rapidly with humanized click delays.");
		addSetting(minCps);
		addSetting(maxCps);
		addSetting(delay);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (!isEnabled() || mc.player == null || mc.gameMode == null) {
			return;
		}
		if (!(mc.gui.screen() instanceof ContainerScreen screen)) {
			return;
		}
		if (!mc.player.containerMenu.getCarried().isEmpty()) {
			return;
		}

		ChestMenu menu = screen.getMenu();
		int chestSlots = menu.getRowCount() * 9;
		if (delay.getValue() <= 0.0) {
			for (int index = 0; index < chestSlots && index < menu.slots.size(); index++) {
				Slot containerSlot = menu.getSlot(index);
				if (containerSlot.hasItem()) {
					mc.gameMode.handleContainerInput(menu.containerId, index, 0, ContainerInput.QUICK_MOVE, mc.player);
				}
			}
			return;
		}
		long waitNanos = (long) (delay.getValue() * 1_000_000.0);
		if (System.nanoTime() - lastClickNanos < waitNanos || !clicks.canClick(minCps.getValue(), maxCps.getValue())) {
			return;
		}
		for (int index = 0; index < chestSlots && index < menu.slots.size(); index++) {
			Slot containerSlot = menu.getSlot(index);
			if (!containerSlot.hasItem()) {
				continue;
			}
			mc.gameMode.handleContainerInput(menu.containerId, index, 0, ContainerInput.QUICK_MOVE, mc.player);
			lastClickNanos = System.nanoTime();
			return;
		}
	}
}
