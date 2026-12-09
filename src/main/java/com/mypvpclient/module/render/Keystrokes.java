package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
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

	private final Deque<Long> leftClicks = new ArrayDeque<>();
	private final Deque<Long> rightClicks = new ArrayDeque<>();
	private boolean hooked;
	private boolean leftDown;
	private boolean rightDown;
	private long lastSampleNanos;

	public Keystrokes() {
		super("Keystrokes", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Displays live WASD, Space, and LMB/RMB CPS boxes on screen.");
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
			if (mc.player == null || mc.font == null || mc.options == null) {
				return;
			}
			sampleClicks(mc);
			int x = 4;
			int y = 100;
			int size = 22;
			int gap = 2;
			drawKey(graphics, mc, x + size + gap, y, size, size, "W", mc.options.keyUp.isDown());
			drawKey(graphics, mc, x, y + size + gap, size, size, "A", mc.options.keyLeft.isDown());
			drawKey(graphics, mc, x + size + gap, y + size + gap, size, size, "S", mc.options.keyDown.isDown());
			drawKey(graphics, mc, x + (size + gap) * 2, y + size + gap, size, size, "D", mc.options.keyRight.isDown());
			int barWidth = size * 3 + gap * 2;
			int barY = y + (size + gap) * 2;
			drawKey(graphics, mc, x, barY, barWidth, 16, "SPACE", mc.options.keyJump.isDown());
			int mouseY = barY + 18;
			int mouseWidth = (barWidth - gap) / 2;
			drawKey(graphics, mc, x, mouseY, mouseWidth, 22, "LMB", mc.mouseHandler.isLeftPressed(), leftClicks.size());
			drawKey(graphics, mc, x + mouseWidth + gap, mouseY, mouseWidth, 22, "RMB", mc.mouseHandler.isRightPressed(), rightClicks.size());
		});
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
