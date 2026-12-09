package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.util.AnimationUtil;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

public class TargetHUD extends Module {
	private static final int BACKGROUND = 0xCC121218;
	private static final int BORDER = 0xFF00E5FF;
	private static final int NAME = 0xFFEEEEEE;
	private static final int DIM = 0xFF8B97A6;
	private static final int TRACK = 0xFF2A2A32;
	private static final long KEEP_NANOS = 3_000_000_000L;
	private static final EquipmentSlot[] ARMOR = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};

	private boolean hooked;
	private LivingEntity target;
	private long lastHitNanos;
	private float displayedHealth = -1.0f;
	private long lastFrameNanos;

	public TargetHUD() {
		super("TargetHUD", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Displays your current target's health bar, armor, and distance.");
	}

	public static void onAttack(LocalPlayer player, Entity attacked) {
		TargetHUD module = ModuleManager.getModule(TargetHUD.class);
		if (module != null && module.isEnabled() && attacked instanceof LivingEntity living && living != player) {
			module.target = living;
			module.lastHitNanos = System.nanoTime();
		}
	}

	@Override
	public void onDisable() {
		target = null;
		displayedHealth = -1.0f;
		lastFrameNanos = 0L;
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mypvpclient", "target_hud"), (graphics, deltaTracker) -> {
			if (!isEnabled()) {
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.font == null || mc.getWindow() == null) {
				return;
			}
			LivingEntity shown = currentTarget(mc);
			if (shown == null) {
				displayedHealth = -1.0f;
				return;
			}
			if (displayedHealth < 0.0f) {
				displayedHealth = shown.getHealth();
			} else {
				displayedHealth = AnimationUtil.lerp(displayedHealth, shown.getHealth(), frameDelta(), 10.0f);
			}
			renderCard(graphics, mc, shown);
		});
	}

	private LivingEntity currentTarget(Minecraft mc) {
		if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living && living != mc.player && living.isAlive()) {
			if (living != target) {
				displayedHealth = living.getHealth();
			}
			target = living;
			lastHitNanos = System.nanoTime();
			return living;
		}
		if (target == null || !target.isAlive() || System.nanoTime() - lastHitNanos > KEEP_NANOS) {
			target = null;
			return null;
		}
		return target;
	}

	private void renderCard(GuiGraphicsExtractor graphics, Minecraft mc, LivingEntity shown) {
		int screenWidth = mc.getWindow().getGuiScaledWidth();
		int screenHeight = mc.getWindow().getGuiScaledHeight();
		int cardWidth = 156;
		int cardHeight = 58;
		int x = screenWidth / 2 + 40;
		int y = screenHeight / 2 - cardHeight / 2;
		if (x + cardWidth > screenWidth - 4) {
			x = screenWidth - cardWidth - 4;
		}
		graphics.fill(x, y, x + cardWidth, y + cardHeight, BACKGROUND);
		graphics.fill(x, y, x + cardWidth, y + 1, BORDER);
		graphics.fill(x, y + cardHeight - 1, x + cardWidth, y + cardHeight, BORDER);
		graphics.fill(x, y, x + 1, y + cardHeight, BORDER);
		graphics.fill(x + cardWidth - 1, y, x + cardWidth, y + cardHeight, BORDER);

		String name = shown.getName().getString();
		graphics.text(mc.font, name, x + 6, y + 5, NAME);
		String distance = String.format(Locale.ROOT, "%.1fm", mc.player.distanceTo(shown));
		graphics.text(mc.font, distance, x + cardWidth - 6 - mc.font.width(distance), y + 5, DIM);

		float maxHealth = Math.max(1.0f, shown.getMaxHealth());
		float ratio = displayedHealth / maxHealth;
		if (ratio < 0.0f) {
			ratio = 0.0f;
		} else if (ratio > 1.0f) {
			ratio = 1.0f;
		}
		int barX = x + 6;
		int barY = y + 18;
		int barWidth = cardWidth - 12;
		graphics.fill(barX, barY, barX + barWidth, barY + 6, TRACK);
		graphics.fill(barX, barY, barX + Math.round(barWidth * ratio), barY + 6, BORDER);
		String health = String.format(Locale.ROOT, "%.1f HP", displayedHealth);
		graphics.text(mc.font, health, barX, barY + 8, NAME);

		int armorX = x + 6;
		int armorY = y + 36;
		for (int i = 0; i < ARMOR.length; i++) {
			ItemStack stack = shown.getItemBySlot(ARMOR[i]);
			int slotX = armorX + i * 18;
			graphics.fill(slotX, armorY, slotX + 16, armorY + 16, 0x66121218);
			if (!stack.isEmpty()) {
				graphics.item(stack, slotX, armorY);
			}
		}
		String armor = "Armor " + shown.getArmorValue();
		graphics.text(mc.font, armor, x + cardWidth - 6 - mc.font.width(armor), armorY + 4, DIM);
	}

	private float frameDelta() {
		long now = System.nanoTime();
		float delta = 0.0f;
		if (lastFrameNanos != 0L) {
			delta = (now - lastFrameNanos) / 1_000_000_000.0f;
			if (delta > 0.05f) {
				delta = 0.05f;
			}
		}
		lastFrameNanos = now;
		return delta;
	}
}
