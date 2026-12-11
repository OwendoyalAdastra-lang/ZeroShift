package com.mypvpclient.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mypvpclient.config.ClientEdition;
import com.mypvpclient.config.ConfigManager;
import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.render.Keystrokes;
import com.mypvpclient.module.render.TargetHUD;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.setting.Setting;
import com.mypvpclient.util.AnimationUtil;
import com.mypvpclient.util.AntiCheatDetector;
import com.mypvpclient.util.ClientKeys;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class ClickGuiScreen extends Screen {
	private static final int COLUMN_WIDTH = 106;
	private static final int COLUMN_SPACING = 110;
	private static final int HEADER_HEIGHT = 18;
	private static final int ROW_HEIGHT = 16;
	private static final int BUTTON_WIDTH = 78;
	private static final int BUTTON_HEIGHT = 16;
	private static final int ACCENT = 0xFF3DDC97;
	private static final int BLATANT_ACCENT = 0xFFFF3B5C;
	private static final int BLATANT_HEADER = 0xFF2A1218;
	private static final int TROLL_ACCENT = 0xFFFFB020;
	private static final int TROLL_HEADER = 0xFF2A2110;
	private static final int ROW_OFF = 0xFF1E1E26;
	private static final int ROW_ON = 0xFF00E5FF;
	private static final int LISTEN_ROW = 0xFF3A2E12;
	private static final int HEADER = 0xFF1E2430;
	private static final int TEXT = 0xFFE8E8E8;
	private static final int TEXT_ON = 0xFF081820;
	private static final int DIM = 0x88080A10;
	private static final int MODAL_BG = 0xF010141C;
	private static final int MODAL_EDGE = 0xFF7EE0FF;
	private static final int CONFIRM_BG = 0xFF14685A;
	private static final int CONFIRM_TEXT = 0xFF7DFFD1;
	private static final int CANCEL_BG = 0xFF5C3336;
	private static final int CANCEL_TEXT = 0xFFFF8E8E;
	private static final int TOGGLE_ON = 0xFF00E5FF;
	private static final int TOGGLE_OFF = 0xFF8E8E8E;
	private static final int TOOLTIP_BG = 0xE614141A;
	private static final int TOOLTIP_EDGE = 0xFF00E5FF;
	private static final int TOOLTIP_TEXT = 0xFFEEEEEE;
	private static final float OPEN_SPEED = 9.0f;
	private static final float HOVER_SPEED = 14.0f;
	private static final float TOGGLE_SPEED = 10.0f;
	private static final float EXPAND_SPEED = 12.0f;
	private static final float SLIDER_SPEED = 14.0f;
	private static final float BOOLEAN_SPEED = 12.0f;
	private static final float TOOLTIP_SPEED = 16.0f;
	private static final String PRESET_LABEL = "Preset: DonutSMP";

	private static final Map<Module.Category, int[]> savedPositions = new EnumMap<>(Module.Category.class);

	private final List<Column> columns = new ArrayList<>();
	private final List<Module> conflictingModules = new ArrayList<>();
	private final List<KeyMapping> conflictingVanilla = new ArrayList<>();
	private final Set<Module> expanded = new HashSet<>();
	private final Map<Module, Float> hoverProgress = new HashMap<>();
	private final Map<Module, Float> toggleProgress = new HashMap<>();
	private final Map<Module, Float> expandProgress = new HashMap<>();
	private final Map<NumberSetting, Float> animatedFill = new HashMap<>();
	private final Map<BooleanSetting, Float> booleanProgress = new HashMap<>();
	private Module listening;
	private Module pendingModule;
	private int pendingKey = GLFW.GLFW_KEY_UNKNOWN;
	private String conflictMessage = "";
	private Column dragging;
	private Module draggingHud;
	private double dragOffsetX;
	private double dragOffsetY;
	private double hudDragOffsetX;
	private double hudDragOffsetY;
	private NumberSetting draggingSlider;
	private Column draggingSliderColumn;
	private int dialogX;
	private int dialogY;
	private int dialogW;
	private int dialogH;
	private int confirmX;
	private int confirmY;
	private int cancelX;
	private int cancelY;
	private int presetX;
	private int presetY;
	private int presetW;
	private int presetH;
	private int adaptX;
	private int adaptY;
	private int adaptW;
	private int adaptH;
	private int lockX;
	private int lockY;
	private int lockW;
	private int lockH;
	private int profileX;
	private int profileY;
	private int profileW;
	private int profileH;
	private float openProgress;
	private float tooltipAlpha;
	private String tooltipText = "";
	private int tooltipX;
	private int tooltipY;
	private long lastFrameNanos;

	public ClickGuiScreen() {
		super(Component.literal("ZeroShift"));
	}

	@Override
	protected void init() {
		columns.clear();
		List<Module.Category> visible = new ArrayList<>();
		for (Module.Category category : Module.Category.values()) {
			if (!allowedModules(category).isEmpty()) {
				visible.add(category);
			}
		}
		int count = visible.size();
		if (count == 0) {
			return;
		}
		int spacing = COLUMN_SPACING;
		int span = COLUMN_WIDTH + (count - 1) * spacing;
		int available = Math.max(COLUMN_WIDTH, this.width - 12);
		if (count > 1 && span > available) {
			spacing = Math.max(COLUMN_WIDTH, (available - COLUMN_WIDTH) / (count - 1));
			span = COLUMN_WIDTH + (count - 1) * spacing;
		}
		int x = Math.max(6, (this.width - span) / 2);
		for (int i = 0; i < visible.size(); i++) {
			Module.Category category = visible.get(i);
			int[] saved = savedPositions.get(category);
			int columnX = saved == null ? x : saved[0];
			int columnY = saved == null ? 18 : saved[1];
			columns.add(new Column(category, columnX, columnY));
			x += spacing;
		}
	}

	@Override
	public void removed() {
		ConfigManager.save();
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return pendingModule == null;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		float deltaSeconds = frameDelta();
		advanceLayout(deltaSeconds);
		double layoutX = layoutX(mouseX);
		double layoutY = layoutY(mouseY);
		boolean overHud = draggingHud != null || moveableHudAt(mouseX, mouseY) != null;
		Module hovered = pendingModule == null && !overHud ? hoveredModule(layoutX, layoutY) : null;
		advanceHover(deltaSeconds, hovered, mouseX, mouseY);

		graphics.fill(0, 0, width, height, withAlpha(DIM, openProgress));
		graphics.pose().pushMatrix();
		float scale = panelScale();
		graphics.pose().scaleAround(scale, scale, width / 2.0f, height / 2.0f);
		for (int i = 0; i < columns.size(); i++) {
			drawColumn(graphics, columns.get(i));
		}
		graphics.pose().popMatrix();
		// Raw GUI pixels, same space as the in-game overlay. Drawn after the scaled columns.
		drawMoveableHud(graphics);
		drawTopBar(graphics, mouseX, mouseY);

		if (tooltipAlpha > 0.01f && tooltipText != null && !tooltipText.isEmpty()) {
			drawTooltip(graphics, tooltipText, tooltipX, tooltipY, tooltipAlpha);
		}
		if (pendingModule != null) {
			drawConflict(graphics);
		}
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

	private void advanceLayout(float deltaSeconds) {
		openProgress = AnimationUtil.lerp(openProgress, 1.0f, deltaSeconds, OPEN_SPEED);
		for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
			Module module = ModuleManager.MODULES.get(i);
			float toggleTarget = module.isEnabled() ? 1.0f : 0.0f;
			Float toggle = toggleProgress.get(module);
			if (toggle == null) {
				toggle = toggleTarget;
			}
			toggleProgress.put(module, AnimationUtil.lerp(toggle, toggleTarget, deltaSeconds, TOGGLE_SPEED));

			float expandTarget = expanded.contains(module) ? 1.0f : 0.0f;
			float expand = expandProgress.getOrDefault(module, 0.0f);
			expandProgress.put(module, AnimationUtil.lerp(expand, expandTarget, deltaSeconds, EXPAND_SPEED));

			List<Setting> settings = module.getSettings();
			for (int s = 0; s < settings.size(); s++) {
				Setting setting = settings.get(s);
				if (setting instanceof NumberSetting number) {
					float target = fillRatio(number);
					Float current = animatedFill.get(number);
					if (current == null) {
						current = target;
					}
					animatedFill.put(number, AnimationUtil.lerp(current, target, deltaSeconds, SLIDER_SPEED));
				} else if (setting instanceof BooleanSetting toggleSetting) {
					float target = toggleSetting.isEnabled() ? 1.0f : 0.0f;
					Float current = booleanProgress.get(toggleSetting);
					if (current == null) {
						current = target;
					}
					booleanProgress.put(toggleSetting, AnimationUtil.lerp(current, target, deltaSeconds, BOOLEAN_SPEED));
				}
			}
		}
	}

	private void advanceHover(float deltaSeconds, Module hovered, int mouseX, int mouseY) {
		for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
			Module module = ModuleManager.MODULES.get(i);
			float target = module == hovered ? 1.0f : 0.0f;
			float current = hoverProgress.getOrDefault(module, 0.0f);
			hoverProgress.put(module, AnimationUtil.lerp(current, target, deltaSeconds, HOVER_SPEED));
		}
		float tipTarget = 0.0f;
		if (hovered != null && hovered.getDescription() != null && !hovered.getDescription().isEmpty()) {
			tipTarget = 1.0f;
			tooltipText = hovered.getDescription();
			tooltipX = mouseX;
			tooltipY = mouseY;
		}
		tooltipAlpha = AnimationUtil.lerp(tooltipAlpha, tipTarget, deltaSeconds, TOOLTIP_SPEED);
	}

	private void drawMoveableHud(GuiGraphicsExtractor graphics) {
		if (minecraft == null) {
			return;
		}
		Keystrokes keys = ModuleManager.getModule(Keystrokes.class);
		if (keys != null) {
			keys.renderPreview(graphics, minecraft, width, height);
		}
		TargetHUD target = ModuleManager.getModule(TargetHUD.class);
		if (target != null) {
			target.renderPreview(graphics, minecraft, width, height);
		}
	}

	private Module moveableHudAt(double mouseX, double mouseY) {
		TargetHUD target = ModuleManager.getModule(TargetHUD.class);
		if (target != null && target.containsHud(mouseX, mouseY, width, height)) {
			return target;
		}
		Keystrokes keys = ModuleManager.getModule(Keystrokes.class);
		if (keys != null && keys.containsHud(mouseX, mouseY, width, height)) {
			return keys;
		}
		return null;
	}

	private float panelScale() {
		return 0.94f + 0.06f * openProgress;
	}

	private double layoutX(double mouseX) {
		float scale = panelScale();
		float center = width / 2.0f;
		return center + (mouseX - center) / scale;
	}

	private double layoutY(double mouseY) {
		float scale = panelScale();
		float center = height / 2.0f;
		return center + (mouseY - center) / scale;
	}

	private void drawColumn(GuiGraphicsExtractor graphics, Column column) {
		clampScroll(column);
		int bodyBottom = column.y + HEADER_HEIGHT + visibleBody(column);
		boolean blatant = column.category == Module.Category.BLATANT;
		boolean troll = column.category == Module.Category.TROLLS;
		int header = blatant ? BLATANT_HEADER : troll ? TROLL_HEADER : HEADER;
		int accent = blatant ? BLATANT_ACCENT : troll ? TROLL_ACCENT : ACCENT;
		int title = blatant ? BLATANT_ACCENT : troll ? TROLL_ACCENT : TEXT;
		graphics.fill(column.x, column.y, column.x + COLUMN_WIDTH, column.y + HEADER_HEIGHT, panel(header));
		graphics.text(font, column.category.name(), column.x + 6, column.y + 5, panel(title));
		graphics.fill(column.x, column.y, column.x + COLUMN_WIDTH, column.y + 1, panel(accent));

		forEachRow(column, (module, setting, bind, rowY, clipTop, clipBottom) -> {
			int top = Math.max(rowY, clipTop);
			int bottom = Math.min(rowY + ROW_HEIGHT, clipBottom);
			int viewTop = column.y + HEADER_HEIGHT;
			int viewBottom = viewTop + visibleBody(column);
			top = Math.max(top, viewTop);
			bottom = Math.min(bottom, viewBottom);
			if (bottom <= top) {
				return;
			}
			graphics.enableScissor(column.x, top, column.x + COLUMN_WIDTH, bottom);
			if (bind) {
				drawBindRow(graphics, column.x, module, rowY);
			} else if (setting == null) {
				drawModuleRow(graphics, column, module, rowY);
			} else {
				drawSettingRow(graphics, column.x, setting, rowY);
			}
			graphics.disableScissor();
		});

		graphics.fill(column.x, bodyBottom - 1, column.x + COLUMN_WIDTH, bodyBottom, panel(0xFF101218));
	}

	private void drawModuleRow(GuiGraphicsExtractor graphics, Column column, Module module, int rowY) {
		float toggle = toggleProgress.getOrDefault(module, module.isEnabled() ? 1.0f : 0.0f);
		float hover = hoverProgress.getOrDefault(module, 0.0f);
		int color = AnimationUtil.lerpColor(ROW_OFF, ROW_ON, toggle);
		color = AnimationUtil.lerpColor(color, 0xFFFFFFFF, hover * 0.22f);
		if (module == listening) {
			color = AnimationUtil.lerpColor(color, LISTEN_ROW, 0.85f);
		}
		graphics.fill(column.x, rowY, column.x + COLUMN_WIDTH, rowY + ROW_HEIGHT - 1, panel(color));
		if (module == listening) {
			graphics.text(font, "Listening...", column.x + 6, rowY + 4, panel(TEXT));
			return;
		}
		String bind = keyName(module.getKeybind());
		int bindWidth = font.width(bind);
		String name = fit(module.getName(), COLUMN_WIDTH - 16 - bindWidth);
		int textColor = AnimationUtil.lerpColor(TEXT, TEXT_ON, toggle);
		graphics.text(font, name, column.x + 6, rowY + 4, panel(textColor));
		graphics.text(font, bind, column.x + COLUMN_WIDTH - 6 - bindWidth, rowY + 4, panel(textColor));
	}

	private void drawSettingRow(GuiGraphicsExtractor graphics, int x, Setting setting, int rowY) {
		int bottom = rowY + ROW_HEIGHT - 1;
		if (setting instanceof BooleanSetting toggle) {
			float progress = booleanProgress.getOrDefault(toggle, toggle.isEnabled() ? 1.0f : 0.0f);
			int background = AnimationUtil.lerpColor(0xFF23262C, 0xFF102830, progress);
			int stateColor = AnimationUtil.lerpColor(TOGGLE_OFF, TOGGLE_ON, progress);
			graphics.fill(x, rowY, x + COLUMN_WIDTH, bottom, panel(background));
			graphics.fill(x, rowY, x + 2, bottom, panel(stateColor));
			String state = toggle.isEnabled() ? "ON" : "OFF";
			int stateWidth = font.width(state);
			String name = fit(setting.getName(), COLUMN_WIDTH - 16 - stateWidth);
			graphics.text(font, name, x + 6, rowY + 4, panel(TEXT));
			graphics.text(font, state, x + COLUMN_WIDTH - 6 - stateWidth, rowY + 4, panel(stateColor));
			return;
		}
		if (!(setting instanceof NumberSetting number)) {
			return;
		}
		float fill = animatedFill.getOrDefault(number, fillRatio(number));
		int fillW = Math.round(fill * COLUMN_WIDTH);
		graphics.fill(x, rowY, x + COLUMN_WIDTH, bottom, panel(0xFF12151C));
		if (fillW > 0) {
			graphics.fill(x, rowY, x + fillW, bottom, panel(0xFF184A38));
			graphics.fill(x, bottom - 2, x + fillW, bottom, panel(ACCENT));
		}
		String value = formatValue(number);
		int valueWidth = font.width(value);
		String name = fit(number.getName(), COLUMN_WIDTH - 16 - valueWidth);
		graphics.text(font, name, x + 6, rowY + 4, panel(TEXT));
		graphics.text(font, value, x + COLUMN_WIDTH - 6 - valueWidth, rowY + 4, panel(ACCENT));
	}

	private void drawBindRow(GuiGraphicsExtractor graphics, int x, Module module, int rowY) {
		int bottom = rowY + ROW_HEIGHT - 1;
		boolean capturing = module == listening;
		int background = capturing ? LISTEN_ROW : 0xFF16181E;
		graphics.fill(x, rowY, x + COLUMN_WIDTH, bottom, panel(background));
		String label = capturing ? "Bind: Listening..." : "Bind: " + keyName(module.getKeybind());
		graphics.text(font, fit(label, COLUMN_WIDTH - 12), x + 6, rowY + 4, panel(capturing ? ACCENT : TEXT));
	}

	private void drawTooltip(GuiGraphicsExtractor graphics, String description, int mouseX, int mouseY, float alpha) {
		int boxW = font.width(description) + 8;
		int boxH = 14;
		int x = mouseX + 8;
		int y = mouseY + 8;
		if (x + boxW > width) {
			x = Math.max(0, width - boxW);
		}
		if (y + boxH > height) {
			y = Math.max(0, height - boxH);
		}
		graphics.fill(x, y, x + boxW, y + boxH, withAlpha(TOOLTIP_BG, alpha));
		graphics.fill(x, y, x + boxW, y + 1, withAlpha(TOOLTIP_EDGE, alpha));
		graphics.fill(x, y + boxH - 1, x + boxW, y + boxH, withAlpha(TOOLTIP_EDGE, alpha));
		graphics.fill(x, y, x + 1, y + boxH, withAlpha(TOOLTIP_EDGE, alpha));
		graphics.fill(x + boxW - 1, y, x + boxW, y + boxH, withAlpha(TOOLTIP_EDGE, alpha));
		graphics.text(font, description, x + 4, y + 3, withAlpha(TOOLTIP_TEXT, alpha));
	}

	private void drawConflict(GuiGraphicsExtractor graphics) {
		layoutConflict();
		graphics.fill(0, 0, width, height, 0xAA080A10);
		graphics.fill(dialogX, dialogY, dialogX + dialogW, dialogY + dialogH, MODAL_BG);
		graphics.fill(dialogX, dialogY, dialogX + dialogW, dialogY + 2, MODAL_EDGE);
		List<String> lines = wrap(conflictMessage + " Replace existing bind?", dialogW - 24);
		for (int i = 0; i < lines.size(); i++) {
			graphics.text(font, lines.get(i), dialogX + 12, dialogY + 12 + i * 12, TEXT);
		}

		graphics.fill(confirmX, confirmY, confirmX + BUTTON_WIDTH, confirmY + BUTTON_HEIGHT, CONFIRM_BG);
		graphics.fill(cancelX, cancelY, cancelX + BUTTON_WIDTH, cancelY + BUTTON_HEIGHT, CANCEL_BG);
		drawCentered(graphics, "[Confirm]", confirmX, confirmY, CONFIRM_TEXT);
		drawCentered(graphics, "[Cancel]", cancelX, cancelY, CANCEL_TEXT);
	}

	private void drawTopBar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		layoutTopBar();
		drawTopButton(graphics, mouseX, mouseY, adaptX, adaptY, adaptW, adaptH, adaptLabel());
		drawTopButton(graphics, mouseX, mouseY, lockX, lockY, lockW, lockH, lockLabel());
		drawTopButton(graphics, mouseX, mouseY, profileX, profileY, profileW, profileH, profileLabel());
		drawTopButton(graphics, mouseX, mouseY, presetX, presetY, presetW, presetH, PRESET_LABEL);
	}

	private void drawTopButton(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int x, int y, int w, int h, String label) {
		boolean hovered = pendingModule == null && inside(mouseX, mouseY, x, y, w, h);
		int background = hovered ? 0xFF1A3A32 : 0xFF12181C;
		graphics.fill(x, y, x + w, y + h, withAlpha(background, openProgress));
		graphics.fill(x, y, x + w, y + 1, withAlpha(ACCENT, openProgress));
		int labelWidth = font.width(label);
		int textColor = hovered ? ACCENT : TEXT;
		graphics.text(font, label, x + (w - labelWidth) / 2, y + 3, withAlpha(textColor, openProgress));
	}

	private void layoutTopBar() {
		int gap = 4;
		int height = 14;
		String adapt = adaptLabel();
		String lock = lockLabel();
		String profile = profileLabel();
		int adaptWidth = font == null ? 118 : font.width(adapt) + 12;
		int lockWidth = font == null ? 128 : font.width(lock) + 12;
		int profileWidth = font == null ? 188 : font.width(profile) + 12;
		int presetWidth = font == null ? 112 : font.width(PRESET_LABEL) + 12;
		int total = adaptWidth + gap + lockWidth + gap + profileWidth + gap + presetWidth;
		int x = Math.max(4, (width - total) / 2);
		int y = 3;
		adaptX = x;
		adaptY = y;
		adaptW = adaptWidth;
		adaptH = height;
		x += adaptWidth + gap;
		lockX = x;
		lockY = y;
		lockW = lockWidth;
		lockH = height;
		x += lockWidth + gap;
		profileX = x;
		profileY = y;
		profileW = profileWidth;
		profileH = height;
		x += profileWidth + gap;
		presetX = x;
		presetY = y;
		presetW = presetWidth;
		presetH = height;
	}

	private static String adaptLabel() {
		return AntiCheatDetector.isAutoAdapt() ? "Auto-Adapt: ON" : "Auto-Adapt: OFF";
	}

	private static String lockLabel() {
		return AntiCheatDetector.allowBlatantOverride ? "Blatant Lock: OFF" : "Blatant Lock: ON";
	}

	private static String profileLabel() {
		return "Profile: " + AntiCheatDetector.getProfile().name();
	}

	private void drawCentered(GuiGraphicsExtractor graphics, String label, int x, int y, int color) {
		int labelWidth = font.width(label);
		graphics.text(font, label, x + (BUTTON_WIDTH - labelWidth) / 2, y + 4, color);
	}

	private void layoutConflict() {
		dialogW = Math.min(440, Math.max(300, width - 40));
		int lineCount = wrap(conflictMessage + " Replace existing bind?", dialogW - 24).size();
		dialogH = 36 + lineCount * 12 + BUTTON_HEIGHT;
		dialogX = (width - dialogW) / 2;
		dialogY = (height - dialogH) / 2;
		int buttonsWidth = BUTTON_WIDTH * 2 + 12;
		int buttonsX = dialogX + (dialogW - buttonsWidth) / 2;
		confirmX = buttonsX;
		cancelX = buttonsX + BUTTON_WIDTH + 12;
		confirmY = dialogY + dialogH - BUTTON_HEIGHT - 12;
		cancelY = confirmY;
	}

	private List<String> wrap(String text, int maxWidth) {
		List<String> lines = new ArrayList<>();
		if (font == null || maxWidth < 20) {
			lines.add(text);
			return lines;
		}
		String[] words = text.split(" ");
		StringBuilder current = new StringBuilder();
		for (String word : words) {
			String trial = current.isEmpty() ? word : current.toString() + " " + word;
			if (font.width(trial) <= maxWidth) {
				current.setLength(0);
				current.append(trial);
			} else {
				if (!current.isEmpty()) {
					lines.add(current.toString());
				}
				current.setLength(0);
				current.append(word);
			}
		}
		if (!current.isEmpty()) {
			lines.add(current.toString());
		}
		if (lines.isEmpty()) {
			lines.add(text);
		}
		return lines;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		int button = ClientKeys.toGlfwButton(event.button());
		if (pendingModule != null) {
			double mouseX = event.x();
			double mouseY = event.y();
			layoutConflict();
			if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, confirmX, confirmY, BUTTON_WIDTH, BUTTON_HEIGHT)) {
				confirmPending();
			} else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, cancelX, cancelY, BUTTON_WIDTH, BUTTON_HEIGHT)) {
				cancelPending();
			}
			return true;
		}

		layoutTopBar();
		if (inside(event.x(), event.y(), adaptX, adaptY, adaptW, adaptH)) {
			if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
				AntiCheatDetector.setAutoAdapt(!AntiCheatDetector.isAutoAdapt());
			}
			return true;
		}
		if (inside(event.x(), event.y(), lockX, lockY, lockW, lockH)) {
			if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
				AntiCheatDetector.setAllowBlatantOverride(!AntiCheatDetector.allowBlatantOverride);
			}
			return true;
		}
		if (inside(event.x(), event.y(), profileX, profileY, profileW, profileH)) {
			if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
				AntiCheatDetector.cycleProfile();
			}
			return true;
		}
		if (inside(event.x(), event.y(), presetX, presetY, presetW, presetH)) {
			if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
				AntiCheatDetector.applyProfile(AntiCheatDetector.AntiCheatProfile.STRICT_SIMULATION);
				if (minecraft.player != null) {
					minecraft.player.sendOverlayMessage(Component.literal("[ZeroShift] Loaded DonutSMP Safe Preset"));
				}
			}
			return true;
		}

		Module hud = moveableHudAt(event.x(), event.y());
		if (hud != null) {
			if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
				draggingHud = hud;
				dragging = null;
				draggingSlider = null;
				draggingSliderColumn = null;
				listening = null;
				hudDragOffsetX = event.x() - hud.anchorX(width);
				hudDragOffsetY = event.y() - hud.anchorY(height);
			}
			return true;
		}

		double mouseX = layoutX(event.x());
		double mouseY = layoutY(event.y());
		for (int i = columns.size() - 1; i >= 0; i--) {
			Column column = columns.get(i);
			if (!contains(column, mouseX, mouseY)) {
				continue;
			}
			if (mouseY < column.y + HEADER_HEIGHT) {
				dragging = column;
				draggingSlider = null;
				draggingSliderColumn = null;
				dragOffsetX = mouseX - column.x;
				dragOffsetY = mouseY - column.y;
				return true;
			}

			Hit hit = hitAt(column, mouseX, mouseY);
			if (hit == null) {
				return true;
			}
			if (hit.bind) {
				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
					listening = hit.module;
					draggingSlider = null;
					draggingSliderColumn = null;
				}
				return true;
			}
			if (hit.setting instanceof BooleanSetting toggle) {
				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
					toggle.toggle();
				}
				return true;
			}
			if (hit.setting instanceof NumberSetting number) {
				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
					draggingSlider = number;
					draggingSliderColumn = column;
					applySlider(number, mouseX, column.x);
				}
				return true;
			}
			if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
				draggingSlider = null;
				draggingSliderColumn = null;
				if (event.hasShiftDown()) {
					listening = hit.module;
				} else {
					listening = null;
					hit.module.toggle();
					feedback(hit.module);
				}
			} else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
				if (!expanded.remove(hit.module)) {
					expanded.add(hit.module);
				}
				clampScroll(column);
			} else if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
				listening = hit.module;
				draggingSlider = null;
				draggingSliderColumn = null;
			}
			return true;
		}

		listening = null;
		draggingSlider = null;
		draggingSliderColumn = null;
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (pendingModule != null) {
			return true;
		}
		if (draggingHud != null) {
			int x = (int) Math.round(event.x() - hudDragOffsetX);
			int y = (int) Math.round(event.y() - hudDragOffsetY);
			draggingHud.setHudPosition(Module.clampHud(x, draggingHud.hudWidth(), width), Module.clampHud(y, draggingHud.hudHeight(), height));
			return true;
		}
		double mouseX = layoutX(event.x());
		double mouseY = layoutY(event.y());
		if (dragging != null) {
			dragging.x = (int) Math.round(mouseX - dragOffsetX);
			dragging.y = (int) Math.round(mouseY - dragOffsetY);
			savedPositions.put(dragging.category, new int[]{dragging.x, dragging.y});
			return true;
		}
		if (draggingSlider != null && draggingSliderColumn != null) {
			applySlider(draggingSlider, mouseX, draggingSliderColumn.x);
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging != null || draggingHud != null || draggingSlider != null) {
			dragging = null;
			draggingHud = null;
			draggingSlider = null;
			draggingSliderColumn = null;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (pendingModule != null || moveableHudAt(mouseX, mouseY) != null) {
			return true;
		}
		double layoutMouseX = layoutX(mouseX);
		double layoutMouseY = layoutY(mouseY);
		for (int i = columns.size() - 1; i >= 0; i--) {
			Column column = columns.get(i);
			if (!contains(column, layoutMouseX, layoutMouseY)) {
				continue;
			}
			int delta = (int) Math.round(scrollY) * ROW_HEIGHT;
			if (delta == 0 && scrollY != 0.0) {
				delta = scrollY > 0.0 ? ROW_HEIGHT : -ROW_HEIGHT;
			}
			column.scroll -= delta;
			clampScroll(column);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = ClientKeys.toGlfwKey(event.key());
		if (pendingModule != null) {
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				confirmPending();
			} else if (key == GLFW.GLFW_KEY_ESCAPE) {
				cancelPending();
			}
			return true;
		}

		if (listening == null) {
			return super.keyPressed(event);
		}

		if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE) {
			listening.setKeybind(GLFW.GLFW_KEY_UNKNOWN);
			listening = null;
			return true;
		}
		if (key != GLFW.GLFW_KEY_UNKNOWN) {
			beginBind(listening, key);
		}
		return true;
	}

	private void beginBind(Module module, int key) {
		listening = null;
		conflictingModules.clear();
		conflictingVanilla.clear();
		List<String> names = new ArrayList<>();

		for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
			Module other = ModuleManager.MODULES.get(i);
			if (other != module && other.getKeybind() == key) {
				conflictingModules.add(other);
				names.add(other.getName());
			}
		}

		if (minecraft != null) {
			KeyEvent probe = new KeyEvent(ClientKeys.toNativeKey(key), 0, 0);
			KeyMapping[] mappings = minecraft.options.keyMappings;
			for (int i = 0; i < mappings.length; i++) {
				KeyMapping mapping = mappings[i];
				if (mapping.matches(probe)) {
					conflictingVanilla.add(mapping);
					names.add(I18n.get(mapping.getName()));
				}
			}
		}

		if (names.isEmpty()) {
			module.setKeybind(key);
			return;
		}

		pendingModule = module;
		pendingKey = key;
		conflictMessage = "Key [" + keyName(key) + "] is already bound to [" + String.join(", ", names) + "].";
	}

	private void confirmPending() {
		Module target = pendingModule;
		int key = pendingKey;
		List<Module> modules = List.copyOf(conflictingModules);
		List<KeyMapping> vanilla = List.copyOf(conflictingVanilla);
		clearPending();

		for (int i = 0; i < modules.size(); i++) {
			modules.get(i).setKeybind(GLFW.GLFW_KEY_UNKNOWN);
		}
		if (!vanilla.isEmpty()) {
			for (int i = 0; i < vanilla.size(); i++) {
				KeyMapping mapping = vanilla.get(i);
				mapping.setKey(InputConstants.UNKNOWN);
				mapping.setDown(false);
			}
			KeyMapping.resetMapping();
		}
		if (target != null && key != GLFW.GLFW_KEY_UNKNOWN) {
			target.setKeybind(key);
		}
	}

	private void cancelPending() {
		clearPending();
	}

	private void clearPending() {
		pendingModule = null;
		pendingKey = GLFW.GLFW_KEY_UNKNOWN;
		conflictMessage = "";
		conflictingModules.clear();
		conflictingVanilla.clear();
	}

	private void feedback(Module module) {
		if (minecraft.player != null) {
			String state = module.isEnabled() ? "enabled" : "disabled";
			minecraft.player.sendOverlayMessage(Component.literal("[ZeroShift] " + module.getName() + " " + state));
		}
	}

	private void applySlider(NumberSetting setting, double mouseX, int rowX) {
		double span = setting.getMax() - setting.getMin();
		if (span <= 0.0) {
			return;
		}
		double t = (mouseX - rowX) / COLUMN_WIDTH;
		if (t < 0.0) {
			t = 0.0;
		} else if (t > 1.0) {
			t = 1.0;
		}
		setting.setValue(setting.getMin() + span * t);
	}

	private Module hoveredModule(double mouseX, double mouseY) {
		for (int i = columns.size() - 1; i >= 0; i--) {
			Column column = columns.get(i);
			if (!contains(column, mouseX, mouseY)) {
				continue;
			}
			Hit hit = hitAt(column, mouseX, mouseY);
			if (hit != null && hit.setting == null && !hit.bind) {
				return hit.module;
			}
			return null;
		}
		return null;
	}

	private Hit hitAt(Column column, double mouseX, double mouseY) {
		clampScroll(column);
		if (mouseY < column.y + HEADER_HEIGHT) {
			return null;
		}
		int viewTop = column.y + HEADER_HEIGHT;
		int viewBottom = viewTop + visibleBody(column);
		Hit[] found = new Hit[1];
		forEachRow(column, (module, setting, bind, rowY, clipTop, clipBottom) -> {
			if (found[0] != null) {
				return;
			}
			int top = Math.max(rowY, clipTop);
			int bottom = Math.min(rowY + ROW_HEIGHT, clipBottom);
			top = Math.max(top, viewTop);
			bottom = Math.min(bottom, viewBottom);
			if (mouseY >= top && mouseY < bottom && mouseX >= column.x && mouseX < column.x + COLUMN_WIDTH) {
				found[0] = new Hit(module, setting, bind);
			}
		});
		return found[0];
	}

	private void forEachRow(Column column, RowConsumer consumer) {
		int y = column.y + HEADER_HEIGHT - column.scroll;
		List<Module> modules = allowedModules(column.category);
		for (int i = 0; i < modules.size(); i++) {
			Module module = modules.get(i);
			consumer.accept(module, null, false, y, y, y + ROW_HEIGHT);
			y += ROW_HEIGHT;
			int drop = expandPixels(module);
			if (drop <= 0) {
				continue;
			}
			int clipTop = y;
			int clipBottom = y + drop;
			List<Setting> settings = module.getSettings();
			for (int s = 0; s < settings.size(); s++) {
				consumer.accept(module, settings.get(s), false, y + s * ROW_HEIGHT, clipTop, clipBottom);
			}
			consumer.accept(module, null, true, y + settings.size() * ROW_HEIGHT, clipTop, clipBottom);
			y += drop;
		}
	}

	private int expandPixels(Module module) {
		int full = (module.getSettings().size() + 1) * ROW_HEIGHT;
		float progress = expandProgress.getOrDefault(module, 0.0f);
		return Math.round(full * progress);
	}

	private static List<Module> allowedModules(Module.Category category) {
		List<Module> modules = ModuleManager.getModulesByCategory(category);
		List<Module> allowed = new ArrayList<>();
		for (int i = 0; i < modules.size(); i++) {
			Module module = modules.get(i);
			if (ClientEdition.isModuleAllowed(module)) {
				allowed.add(module);
			}
		}
		return allowed;
	}

	private int contentHeight(Column column) {
		List<Module> modules = allowedModules(column.category);
		int body = modules.size() * ROW_HEIGHT;
		for (int i = 0; i < modules.size(); i++) {
			body += expandPixels(modules.get(i));
		}
		return body;
	}

	private int maxVisible(Column column) {
		int available = height - (column.y + HEADER_HEIGHT) - 4;
		return Math.max(ROW_HEIGHT, available);
	}

	private int visibleBody(Column column) {
		return Math.min(contentHeight(column), maxVisible(column));
	}

	private void clampScroll(Column column) {
		int maxScroll = Math.max(0, contentHeight(column) - maxVisible(column));
		if (column.scroll < 0) {
			column.scroll = 0;
		} else if (column.scroll > maxScroll) {
			column.scroll = maxScroll;
		}
	}

	private boolean contains(Column column, double mouseX, double mouseY) {
		clampScroll(column);
		int bottom = column.y + HEADER_HEIGHT + visibleBody(column);
		return mouseX >= column.x && mouseX < column.x + COLUMN_WIDTH && mouseY >= column.y && mouseY < bottom;
	}

	private int panel(int color) {
		return withAlpha(color, openProgress);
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

	private static float fillRatio(NumberSetting number) {
		double span = number.getMax() - number.getMin();
		if (span <= 0.0) {
			return 0.0f;
		}
		double t = (number.getValue() - number.getMin()) / span;
		if (t < 0.0) {
			t = 0.0;
		} else if (t > 1.0) {
			t = 1.0;
		}
		return (float) t;
	}

	private String fit(String text, int maxWidth) {
		if (font == null || font.width(text) <= maxWidth) {
			return text;
		}
		String trimmed = text;
		while (trimmed.length() > 1 && font.width(trimmed + "...") > maxWidth) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed + "...";
	}

	private static String formatValue(NumberSetting setting) {
		double increment = setting.getIncrement();
		double value = setting.getValue();
		if (increment >= 1.0) {
			return Integer.toString((int) Math.round(value));
		}
		if (increment >= 0.1 - 1.0e-9) {
			return String.format(Locale.US, "%.1f", value);
		}
		return String.format(Locale.US, "%.2f", value);
	}

	private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	private static String keyName(int key) {
		return ClientKeys.keyName(key);
	}

	@FunctionalInterface
	private interface RowConsumer {
		void accept(Module module, Setting setting, boolean bind, int rowY, int clipTop, int clipBottom);
	}

	private static final class Hit {
		private final Module module;
		private final Setting setting;
		private final boolean bind;

		private Hit(Module module, Setting setting, boolean bind) {
			this.module = module;
			this.setting = setting;
			this.bind = bind;
		}
	}

	private static final class Column {
		private final Module.Category category;
		private int x;
		private int y;
		private int scroll;

		private Column(Module.Category category, int x, int y) {
			this.category = category;
			this.x = x;
			this.y = y;
		}
	}
}
