package com.mypvpclient.module.trolls;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** A translucent color wash drawn on the local HUD. It does not change the world or send packets. */
public class Tint extends Module {
	private final NumberSetting hue = new NumberSetting("Hue", this, 200.0, 0.0, 360.0, 15.0);
	private final NumberSetting strength = new NumberSetting("Strength", this, 32.0, 10.0, 70.0, 2.0);
	private final BooleanSetting rainbow = new BooleanSetting("Rainbow", this, false);
	private final BooleanSetting coverMenus = new BooleanSetting("Cover Menus", this, false);

	private boolean hooked;
	private float spin;

	public Tint() {
		super("Tint", Category.TROLLS, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Washes your screen in a color. Only you see it, and it sends nothing.");
		addSetting(hue);
		addSetting(strength);
		addSetting(rainbow);
		addSetting(coverMenus);
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mypvpclient", "tint"), (graphics, deltaTracker) -> {
			if (!isEnabled()) {
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			if (mc.getWindow() == null) {
				return;
			}
			if (mc.gui.screen() != null && !coverMenus.isEnabled()) {
				return;
			}
			float turn = (float) (hue.getValue() / 360.0);
			if (rainbow.isEnabled()) {
				spin += 0.004f;
				if (spin > 1.0f) {
					spin -= 1.0f;
				}
				turn = spin;
			}
			int alpha = (int) strength.getValue();
			int color = hsb(turn, alpha);
			graphics.fill(0, 0, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), color);
		});
	}

	private static int hsb(float hueTurn, int alpha) {
		float wrapped = hueTurn % 1.0f;
		if (wrapped < 0.0f) {
			wrapped += 1.0f;
		}
		float sector = wrapped * 6.0f;
		int band = (int) sector;
		float fraction = sector - band;
		float red = 0.0f;
		float green = 0.0f;
		float blue = 0.0f;
		switch (band) {
			case 0 -> {
				red = 1.0f;
				green = fraction;
			}
			case 1 -> {
				red = 1.0f - fraction;
				green = 1.0f;
			}
			case 2 -> {
				green = 1.0f;
				blue = fraction;
			}
			case 3 -> {
				green = 1.0f - fraction;
				blue = 1.0f;
			}
			case 4 -> {
				red = fraction;
				blue = 1.0f;
			}
			default -> {
				red = 1.0f;
				blue = 1.0f - fraction;
			}
		}
		int r = Math.round(red * 255.0f);
		int g = Math.round(green * 255.0f);
		int b = Math.round(blue * 255.0f);
		return (alpha << 24) | (r << 16) | (g << 8) | b;
	}
}
