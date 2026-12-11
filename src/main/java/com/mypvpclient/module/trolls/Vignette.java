package com.mypvpclient.module.trolls;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Darkens the edges of the local screen. It is not the nausea overlay and it sends nothing. */
public class Vignette extends Module {
	private final NumberSetting strength = new NumberSetting("Strength", this, 100.0, 40.0, 160.0, 10.0);
	private final NumberSetting thickness = new NumberSetting("Thickness", this, 40.0, 16.0, 72.0, 4.0);
	private final BooleanSetting coverMenus = new BooleanSetting("Cover Menus", this, false);

	private boolean hooked;

	public Vignette() {
		super("Vignette", Category.TROLLS, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Darkens the edges of your screen. Only you see it, and it sends nothing.");
		addSetting(strength);
		addSetting(thickness);
		addSetting(coverMenus);
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mypvpclient", "vignette"), (graphics, deltaTracker) -> {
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
			int width = mc.getWindow().getGuiScaledWidth();
			int height = mc.getWindow().getGuiScaledHeight();
			int band = (int) thickness.getValue();
			int color = ((int) strength.getValue()) << 24;
			int soft = (((int) strength.getValue()) / 2) << 24;
			int fade = Math.max(4, band / 2);
			graphics.fill(0, 0, width, band, color);
			graphics.fill(0, band, width, band + fade, soft);
			graphics.fill(0, height - band, width, height, color);
			graphics.fill(0, height - band - fade, width, height - band, soft);
			graphics.fill(0, 0, band, height, color);
			graphics.fill(band, 0, band + fade, height, soft);
			graphics.fill(width - band, 0, width, height, color);
			graphics.fill(width - band - fade, 0, width - band, height, soft);
		});
	}
}
