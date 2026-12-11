package com.mypvpclient.module.render;

import com.mypvpclient.config.ClientEdition;
import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.combat.ComboCounter;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.util.AnimationUtil;
import com.mypvpclient.util.AntiCheatDetector;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class HUD extends Module {
	private static final int WATERMARK = 0xFF7EE0FF;
	private static final int PROFILE = 0xFF8B97A6;
	private static final int MODULE = 0xFFE8E8E8;
	private static final int ACCENT = 0xFF00E5FF;
	private static final float SLIDE_SPEED = 12.0f;
	private static final float ROW_HEIGHT = 10.0f;

	private final BooleanSetting showWatermark = new BooleanSetting("Watermark", this, true);
	private final BooleanSetting showProfile = new BooleanSetting("Profile", this, true);
	private final BooleanSetting showModules = new BooleanSetting("Module List", this, true);
	private final BooleanSetting showCombo = new BooleanSetting("Combo", this, true);
	private final Map<Module, Float> slideProgress = new HashMap<>();
	private boolean hooked;
	private long lastFrameNanos;

	public HUD() {
		super("HUD", Category.RENDER, GLFW.GLFW_KEY_H, true);
		setDescription("Displays client watermark and active module list on screen.");
		addSetting(showWatermark);
		addSetting(showProfile);
		addSetting(showModules);
		addSetting(showCombo);
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		// HudRenderCallback was removed in the 26.1 API rename. HudElementRegistry is the replacement.
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mypvpclient", "hud"), (graphics, deltaTracker) -> {
			if (!isEnabled()) {
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.font == null) {
				return;
			}
			float deltaSeconds = frameDelta();
			float y = 4.0f;
			if (showWatermark.isEnabled()) {
				graphics.text(mc.font, ClientEdition.watermark(SharedConstants.getCurrentVersion().name()), 4, 4, WATERMARK);
				y = 14.0f;
			}
			if (showProfile.isEnabled()) {
				graphics.text(mc.font, "Profile: " + AntiCheatDetector.getProfile().name(), 4, Math.round(y), PROFILE);
				y += 12.0f;
			}
			ComboCounter combo = ModuleManager.getModule(ComboCounter.class);
			if (showCombo.isEnabled() && combo != null && combo.isEnabled() && ComboCounter.getCombo() > 0 && mc.getWindow() != null) {
				String comboText = "Combo " + ComboCounter.getCombo();
				int comboX = mc.getWindow().getGuiScaledWidth() - mc.font.width(comboText) - 4;
				graphics.text(mc.font, comboText, comboX, 4, ACCENT);
			}
			if (!showModules.isEnabled()) {
				return;
			}
			for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
				Module module = ModuleManager.MODULES.get(i);
				if (!ClientEdition.isModuleAllowed(module)) {
					continue;
				}
				float target = module.isEnabled() ? 1.0f : 0.0f;
				Float current = slideProgress.get(module);
				if (current == null) {
					if (target == 0.0f) {
						continue;
					}
					current = 1.0f;
					slideProgress.put(module, current);
				} else if (target == 0.0f && current < 0.01f) {
					slideProgress.remove(module);
					continue;
				}
				float progress = AnimationUtil.lerp(current, target, deltaSeconds, SLIDE_SPEED);
				if (progress != current) {
					slideProgress.put(module, progress);
				}
				if (progress < 0.01f) {
					continue;
				}
				String name = module.getName();
				int textWidth = mc.font.width(name);
				int textX = Math.round(-textWidth + (textWidth + 6.0f) * progress);
				int rowY = Math.round(y);
				int alphaColor = withAlpha(MODULE, progress);
				graphics.fill(textX - 3, rowY, textX - 1, rowY + 8, withAlpha(ACCENT, progress));
				graphics.text(mc.font, name, textX, rowY, alphaColor);
				y += ROW_HEIGHT * progress;
			}
		});
	}

	private float frameDelta() {
		long now = System.nanoTime();
		float deltaSeconds = 0.0f;
		if (lastFrameNanos != 0L) {
			deltaSeconds = (now - lastFrameNanos) / 1_000_000_000.0f;
			if (deltaSeconds > 0.05f) {
				deltaSeconds = 0.05f;
			}
		}
		lastFrameNanos = now;
		return deltaSeconds;
	}

	private static int withAlpha(int color, float alpha) {
		int a = Math.round(((color >>> 24) & 0xFF) * alpha);
		if (a < 0) {
			a = 0;
		} else if (a > 255) {
			a = 255;
		}
		return (a << 24) | (color & 0x00FFFFFF);
	}
}
