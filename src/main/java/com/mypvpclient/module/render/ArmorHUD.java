package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class ArmorHUD extends Module {
	private static final EquipmentSlot[] SLOTS = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};
	private static final int EMPTY = 0x66121218;

	private final BooleanSetting showPercent = new BooleanSetting("Show Percent", this, true);
	private final BooleanSetting emptySlots = new BooleanSetting("Empty Slots", this, true);
	private boolean hooked;

	public ArmorHUD() {
		super("ArmorHUD", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Displays your worn armor pieces and durability percentages.");
		addSetting(showPercent);
		addSetting(emptySlots);
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mypvpclient", "armor_hud"), (graphics, deltaTracker) -> {
			if (!isEnabled()) {
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.font == null || mc.getWindow() == null) {
				return;
			}
			int screenWidth = mc.getWindow().getGuiScaledWidth();
			int screenHeight = mc.getWindow().getGuiScaledHeight();
			int slot = 20;
			int total = SLOTS.length * slot;
			int x = screenWidth / 2 - total / 2;
			int y = screenHeight - 68;
			for (int i = 0; i < SLOTS.length; i++) {
				int slotX = x + i * slot;
				ItemStack stack = mc.player.getItemBySlot(SLOTS[i]);
				if (stack.isEmpty() && !emptySlots.isEnabled()) {
					continue;
				}
				graphics.fill(slotX, y, slotX + 16, y + 16, EMPTY);
				if (!stack.isEmpty()) {
					graphics.item(stack, slotX, y);
				}
				if (showPercent.isEnabled() && stack.isDamageableItem() && stack.getMaxDamage() > 0) {
					int percent = (stack.getMaxDamage() - stack.getDamageValue()) * 100 / stack.getMaxDamage();
					String text = percent + "%";
					int color = percent > 50 ? 0xFF55FF55 : percent > 25 ? 0xFFFFFF55 : 0xFFFF5555;
					graphics.text(mc.font, text, slotX + 8 - mc.font.width(text) / 2, y - 10, color);
				}
			}
		});
	}
}
