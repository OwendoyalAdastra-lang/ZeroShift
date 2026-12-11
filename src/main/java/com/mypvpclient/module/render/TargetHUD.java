package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.ui.ClickGuiScreen;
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
	private static final int CARD_WIDTH = 156;
	private static final int CARD_HEIGHT = 58;
	private static final EquipmentSlot[] ARMOR = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};

	private final BooleanSetting showDistance = new BooleanSetting("Show Distance", this, true);
	private final BooleanSetting showArmor = new BooleanSetting("Show Armor", this, true);

	private boolean hooked;
	private LivingEntity target;
	private long lastHitNanos;
	private float displayedHealth = -1.0f;
	private long lastFrameNanos;

	public TargetHUD() {
		super("TargetHUD", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Displays your current target's health, armor, and distance. Drag the card in the ClickGUI.");
		addSetting(showDistance);
		addSetting(showArmor);
	}

	@Override
	public boolean storesHudPosition() {
		return true;
	}

	@Override
	public int hudWidth() {
		return CARD_WIDTH;
	}

	@Override
	public int hudHeight() {
		return CARD_HEIGHT;
	}

	@Override
	public int anchorX(int screenWidth) {
		int x = hasHudPosition() ? getHudX() : screenWidth / 2 + 40;
		if (!hasHudPosition() && x + CARD_WIDTH > screenWidth - 4) {
			x = screenWidth - CARD_WIDTH - 4;
		}
		return clampHud(x, CARD_WIDTH, screenWidth);
	}

	@Override
	public int anchorY(int screenHeight) {
		int y = hasHudPosition() ? getHudY() : screenHeight / 2 - CARD_HEIGHT / 2;
		return clampHud(y, CARD_HEIGHT, screenHeight);
	}

	public void renderPreview(GuiGraphicsExtractor graphics, Minecraft mc, int screenWidth, int screenHeight) {
		if (!isEnabled() || mc.font == null) {
			return;
		}
		int x = anchorX(screenWidth);
		int y = anchorY(screenHeight);
		LivingEntity shown = mc.player == null ? null : currentTarget(mc);
		if (shown == null) {
			displayedHealth = -1.0f;
			paintCard(graphics, mc, x, y, null, "No target", "--", 0.0f, 20.0f);
			return;
		}
		smoothHealth(shown);
		String distance = String.format(Locale.ROOT, "%.1fm", mc.player.distanceTo(shown));
		paintCard(graphics, mc, x, y, shown, shown.getName().getString(), distance, displayedHealth, shown.getMaxHealth());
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
			if (mc.gui.screen() instanceof ClickGuiScreen) {
				return;
			}
			LivingEntity shown = currentTarget(mc);
			if (shown == null) {
				displayedHealth = -1.0f;
				return;
			}
			smoothHealth(shown);
			int x = anchorX(mc.getWindow().getGuiScaledWidth());
			int y = anchorY(mc.getWindow().getGuiScaledHeight());
			String distance = String.format(Locale.ROOT, "%.1fm", mc.player.distanceTo(shown));
			paintCard(graphics, mc, x, y, shown, shown.getName().getString(), distance, displayedHealth, shown.getMaxHealth());
		});
	}

	private void smoothHealth(LivingEntity shown) {
		if (displayedHealth < 0.0f) {
			displayedHealth = shown.getHealth();
		} else {
			displayedHealth = AnimationUtil.lerp(displayedHealth, shown.getHealth(), frameDelta(), 10.0f);
		}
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

	private void paintCard(GuiGraphicsExtractor graphics, Minecraft mc, int x, int y, LivingEntity shown, String name, String distance, float healthValue, float maxHealth) {
		graphics.fill(x, y, x + CARD_WIDTH, y + CARD_HEIGHT, BACKGROUND);
		graphics.fill(x, y, x + CARD_WIDTH, y + 1, BORDER);
		graphics.fill(x, y + CARD_HEIGHT - 1, x + CARD_WIDTH, y + CARD_HEIGHT, BORDER);
		graphics.fill(x, y, x + 1, y + CARD_HEIGHT, BORDER);
		graphics.fill(x + CARD_WIDTH - 1, y, x + CARD_WIDTH, y + CARD_HEIGHT, BORDER);

		graphics.text(mc.font, name, x + 6, y + 5, NAME);
		if (showDistance.isEnabled()) {
			graphics.text(mc.font, distance, x + CARD_WIDTH - 6 - mc.font.width(distance), y + 5, DIM);
		}

		float ratio = healthValue / Math.max(1.0f, maxHealth);
		if (ratio < 0.0f) {
			ratio = 0.0f;
		} else if (ratio > 1.0f) {
			ratio = 1.0f;
		}
		int barX = x + 6;
		int barY = y + 18;
		int barWidth = CARD_WIDTH - 12;
		graphics.fill(barX, barY, barX + barWidth, barY + 6, TRACK);
		graphics.fill(barX, barY, barX + Math.round(barWidth * ratio), barY + 6, BORDER);
		String health = String.format(Locale.ROOT, "%.1f HP", healthValue);
		graphics.text(mc.font, health, barX, barY + 8, NAME);

		if (!showArmor.isEnabled()) {
			return;
		}
		int armorX = x + 6;
		int armorY = y + 36;
		for (int i = 0; i < ARMOR.length; i++) {
			ItemStack stack = shown == null ? ItemStack.EMPTY : shown.getItemBySlot(ARMOR[i]);
			int slotX = armorX + i * 18;
			graphics.fill(slotX, armorY, slotX + 16, armorY + 16, 0x66121218);
			if (!stack.isEmpty()) {
				graphics.item(stack, slotX, armorY);
			}
		}
		String armor = "Armor " + (shown == null ? 0 : shown.getArmorValue());
		graphics.text(mc.font, armor, x + CARD_WIDTH - 6 - mc.font.width(armor), armorY + 4, DIM);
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
