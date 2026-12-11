package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.ui.ClickGuiScreen;
import java.util.ArrayDeque;
import java.util.Deque;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class Keystrokes extends Module {
	private static final int IDLE = 0xCC121218;
	private static final int PRESSED = 0xCC14343A;
	private static final int BORDER = 0xFF00E5FF;
	private static final int TEXT = 0xFFEEEEEE;
	private static final long CPS_WINDOW = 1_000_000_000L;
	private static final int KEY = 22;
	private static final int GAP = 2;
	private static final int WIDTH = KEY * 3 + GAP * 2;
	private static final int HEIGHT = (KEY + GAP) * 2 + 16 + GAP + KEY;

	private final BooleanSetting showCps = new BooleanSetting("Show CPS", this, true);
	private final Deque<Long> leftClicks = new ArrayDeque<>();
	private final Deque<Long> rightClicks = new ArrayDeque<>();
	private boolean hooked;
	private boolean leftDown;
	private boolean rightDown;
	private long lastSampleNanos;

	public Keystrokes() {
		super("Keystrokes", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Displays live WASD, Space, and LMB/RMB CPS boxes. Drag the widget in the ClickGUI.");
		addSetting(showCps);
	}

	@Override
	public boolean storesHudPosition() {
		return true;
	}

	@Override
	public int hudWidth() {
		return WIDTH;
	}

	@Override
	public int hudHeight() {
		return HEIGHT;
	}

	@Override
	public int anchorX(int screenWidth) {
		return clampHud(hasHudPosition() ? getHudX() : 4, WIDTH, screenWidth);
	}

	@Override
	public int anchorY(int screenHeight) {
		return clampHud(hasHudPosition() ? getHudY() : 100, HEIGHT, screenHeight);
	}

	public void renderPreview(GuiGraphicsExtractor graphics, Minecraft mc, int screenWidth, int screenHeight) {
		if (!isEnabled() || mc.font == null || mc.options == null) {
			return;
		}
		renderAt(graphics, mc, anchorX(screenWidth), anchorY(screenHeight));
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mypvpclient", "keystrokes"), (graphics, deltaTracker) -> {
			if (!isEnabled()) {
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.font == null || mc.options == null || mc.getWindow() == null) {
				return;
			}
			if (mc.gui.screen() instanceof ClickGuiScreen) {
				return;
			}
			sampleClicks(mc);
			renderAt(graphics, mc, anchorX(mc.getWindow().getGuiScaledWidth()), anchorY(mc.getWindow().getGuiScaledHeight()));
		});
	}

	private void renderAt(GuiGraphicsExtractor graphics, Minecraft mc, int x, int y) {
		drawKey(graphics, mc, x + KEY + GAP, y, KEY, KEY, "W", mc.options.keyUp.isDown());
		drawKey(graphics, mc, x, y + KEY + GAP, KEY, KEY, "A", mc.options.keyLeft.isDown());
		drawKey(graphics, mc, x + KEY + GAP, y + KEY + GAP, KEY, KEY, "S", mc.options.keyDown.isDown());
		drawKey(graphics, mc, x + (KEY + GAP) * 2, y + KEY + GAP, KEY, KEY, "D", mc.options.keyRight.isDown());
		int barY = y + (KEY + GAP) * 2;
		drawKey(graphics, mc, x, barY, WIDTH, 16, "SPACE", mc.options.keyJump.isDown());
		int mouseY = barY + 18;
		int mouseWidth = (WIDTH - GAP) / 2;
		int left = showCps.isEnabled() ? leftClicks.size() : -1;
		int right = showCps.isEnabled() ? rightClicks.size() : -1;
		drawKey(graphics, mc, x, mouseY, mouseWidth, KEY, "LMB", mc.mouseHandler.isLeftPressed(), left);
		drawKey(graphics, mc, x + mouseWidth + GAP, mouseY, mouseWidth, KEY, "RMB", mc.mouseHandler.isRightPressed(), right);
	}

	private void sampleClicks(Minecraft mc) {
		long now = System.nanoTime();
		if (lastSampleNanos != 0L && now - lastSampleNanos < 5_000_000L) {
			return;
		}
		lastSampleNanos = now;
		boolean left = mc.mouseHandler.isLeftPressed();
		boolean right = mc.mouseHandler.isRightPressed();
		if (left && !leftDown) {
			leftClicks.addLast(now);
		}
		if (right && !rightDown) {
			rightClicks.addLast(now);
		}
		leftDown = left;
		rightDown = right;
		prune(leftClicks, now);
		prune(rightClicks, now);
	}

	private static void prune(Deque<Long> clicks, long now) {
		long cutoff = now - CPS_WINDOW;
		while (!clicks.isEmpty() && clicks.peekFirst() < cutoff) {
			clicks.removeFirst();
		}
	}

	private static void drawKey(GuiGraphicsExtractor graphics, Minecraft mc, int x, int y, int width, int height, String label, boolean pressed) {
		drawKey(graphics, mc, x, y, width, height, label, pressed, -1);
	}

	private static void drawKey(GuiGraphicsExtractor graphics, Minecraft mc, int x, int y, int width, int height, String label, boolean pressed, int cps) {
		graphics.fill(x, y, x + width, y + height, pressed ? PRESSED : IDLE);
		graphics.fill(x, y, x + width, y + 1, BORDER);
		graphics.fill(x, y + height - 1, x + width, y + height, BORDER);
		graphics.fill(x, y, x + 1, y + height, BORDER);
		graphics.fill(x + width - 1, y, x + width, y + height, BORDER);
		String text = cps >= 0 ? label + " " + cps : label;
		int textX = x + (width - mc.font.width(text)) / 2;
		int textY = y + (height - 8) / 2;
		graphics.text(mc.font, text, textX, textY, TEXT);
	}
}
