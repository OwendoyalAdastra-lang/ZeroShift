package com.mypvpclient.module.trolls;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Method;

/**
 * Fullscreen invert of the framebuffer already drawn this frame.
 * GUI_INVERT blends locally. Nothing is sent to the server.
 */
public class Invert extends Module {
	// 26.3 moved RenderPipeline out of com.mojang.blaze3d.pipeline. A direct GUI_INVERT read
	// compiled on 26.2 throws NoSuchFieldError there, which takes the whole client down.
	private static final Object INVERT_PIPELINE = readInvertPipeline();
	private static Method invertFill;
	private static boolean invertFillMissing;

	private final BooleanSetting coverMenus = new BooleanSetting("Cover Menus", this, false);
	private boolean hooked;

	public Invert() {
		super("Invert", Category.TROLLS, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Flips the colors on your screen. Only you see it, and it sends nothing.");
		addSetting(coverMenus);
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mypvpclient", "invert"), (graphics, deltaTracker) -> {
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
			paintInvert(graphics, width, height);
		});
	}

	private static Object readInvertPipeline() {
		try {
			return Class.forName("net.minecraft.client.renderer.RenderPipelines").getField("GUI_INVERT").get(null);
		} catch (ReflectiveOperationException ignored) {
			return null;
		}
	}

	private static void paintInvert(Object graphics, int width, int height) {
		if (INVERT_PIPELINE == null || invertFillMissing) {
			return;
		}
		try {
			Method fill = invertFill;
			if (fill == null) {
				fill = findInvertFill(graphics.getClass());
				if (fill == null) {
					invertFillMissing = true;
					return;
				}
				invertFill = fill;
			}
			fill.invoke(graphics, INVERT_PIPELINE, 0, 0, width, height, 0xFFFFFFFF);
		} catch (ReflectiveOperationException ignored) {
			invertFillMissing = true;
		}
	}

	private static Method findInvertFill(Class<?> graphicsType) {
		for (Method method : graphicsType.getMethods()) {
			if (!method.getName().equals("fill")) {
				continue;
			}
			Class<?>[] params = method.getParameterTypes();
			if (params.length == 6
					&& params[0].isInstance(INVERT_PIPELINE)
					&& params[1] == int.class
					&& params[2] == int.class
					&& params[3] == int.class
					&& params[4] == int.class
					&& params[5] == int.class) {
				return method;
			}
		}
		return null;
	}
}
