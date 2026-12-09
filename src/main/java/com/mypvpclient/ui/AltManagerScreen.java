package com.mypvpclient.ui;

import com.mypvpclient.alt.AltAccount;
import com.mypvpclient.alt.AltManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.User;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Title-screen account list. Offline names switch immediately. Microsoft uses a browser code. */
public final class AltManagerScreen extends Screen {
	private static final int ROW_H = 22;
	private static final int BG = 0xFF0C0E14;
	private static final int PANEL = 0xFF141820;
	private static final int ROW = 0xFF1A1E28;
	private static final int ROW_ACTIVE = 0xFF17352C;
	private static final int ACCENT = 0xFF3DDC97;
	private static final int TEXT = 0xFFEEEEEE;
	private static final int MUTED = 0xFF9AA3B2;

	private final Screen parent;
	private final List<Row> rows = new ArrayList<>();
	private EditBox usernameBox;
	private Button copyButton;
	private String typed = "";
	private String status = "";
	private int scroll;
	private int listX;
	private int listTop;
	private int listW;
	private int listBottom;
	private int rightX;
	private int rightW;
	private boolean rebuildQueued;

	public AltManagerScreen(Screen parent) {
		super(Component.literal("Alt Manager"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		AltManager.load();
		rows.clear();
		listX = 8;
		listW = Math.min(260, Math.max(180, this.width / 2 - 16));
		listTop = 40;
		listBottom = this.height - 8;
		rightX = listX + listW + 12;
		rightW = Math.max(140, this.width - rightX - 8);

		if (status.isEmpty() && !AltManager.statusLine().isEmpty()) {
			status = AltManager.statusLine();
		}

		usernameBox = new EditBox(this.font, rightX, 48, rightW, 20, Component.literal("Username"));
		usernameBox.setMaxLength(16);
		usernameBox.setHint(Component.literal("Username"));
		usernameBox.setValue(typed);
		usernameBox.setResponder(value -> typed = value == null ? "" : value);
		addRenderableWidget(usernameBox);

		addRenderableWidget(Button.builder(Component.literal("Add / Login Offline"), button -> loginTyped())
				.bounds(rightX, 74, rightW, 20)
				.build());
		addRenderableWidget(Button.builder(Component.literal("Login with Microsoft"), button -> startMicrosoft())
				.bounds(rightX, 98, rightW, 20)
				.build());
		copyButton = addRenderableWidget(Button.builder(Component.literal("Copy Code"), button -> copyCode())
				.bounds(rightX, 140, Math.min(110, rightW), 20)
				.build());
		copyButton.active = !AltManager.userCode().isEmpty();
		addRenderableWidget(Button.builder(Component.literal("Back"), button -> onClose())
				.bounds(rightX, this.height - 26, 100, 20)
				.build());

		List<AltAccount> snapshot = new ArrayList<>(AltManager.accounts());
		for (int i = 0; i < snapshot.size(); i++) {
			AltAccount account = snapshot.get(i);
			Button login = addRenderableWidget(Button.builder(Component.literal("Login"), button -> loginSaved(account))
					.bounds(0, 0, 46, 18)
					.build());
			Button delete = addRenderableWidget(Button.builder(Component.literal("Delete"), button -> delete(account))
					.bounds(0, 0, 50, 18)
					.build());
			rows.add(new Row(account, login, delete));
		}
		layoutRows();
		setInitialFocus(usernameBox);
	}

	@Override
	public void tick() {
		if (copyButton != null) {
			copyButton.active = !AltManager.userCode().isEmpty();
		}
		if (rebuildQueued) {
			rebuildQueued = false;
			rebuildWidgets();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, BG);
		graphics.fill(listX, listTop, listX + listW, listBottom, PANEL);
		graphics.fill(rightX - 6, 32, this.width - 6, this.height - 6, PANEL);

		User user = this.minecraft.getUser();
		String name = user == null || user.getName() == null ? "Unknown" : user.getName();
		graphics.text(this.font, "Alt Manager", 8, 8, ACCENT);
		graphics.text(this.font, "Active: " + name + " (" + AltManager.sessionLabel(user) + ")", 8, 22, TEXT);
		graphics.text(this.font, "Saved accounts", listX + 4, listTop - 12, MUTED);
		graphics.text(this.font, "Offline username", rightX, 36, MUTED);

		graphics.enableScissor(listX, listTop, listX + listW, listBottom);
		try {
			if (rows.isEmpty()) {
				graphics.text(this.font, "No saved accounts.", listX + 6, listTop + 8, MUTED);
			}
			for (int i = 0; i < rows.size(); i++) {
				Row row = rows.get(i);
				if (!row.login.visible) {
					continue;
				}
				boolean current = user != null && name.equals(row.account.username)
						&& AltManager.offlineSession(user) != row.account.microsoft;
				graphics.fill(listX + 2, row.login.getY() - 2, listX + listW - 2, row.login.getY() + 18, current ? ROW_ACTIVE : ROW);
				String label = row.account.microsoft ? "Microsoft" : "Offline";
				int labelW = this.font.width(label);
				int nameMax = Math.max(16, listW - 116 - labelW);
				graphics.text(this.font, this.font.plainSubstrByWidth(row.account.username, nameMax), listX + 6, row.login.getY() + 4, TEXT);
				graphics.text(this.font, label, listX + listW - 108 - labelW, row.login.getY() + 4, row.account.microsoft ? 0xFF7EB6FF : MUTED);
			}
		} finally {
			graphics.disableScissor();
		}

		String code = AltManager.userCode();
		if (!code.isEmpty()) {
			graphics.text(this.font, "Code: " + code, rightX, 124, ACCENT);
			graphics.text(this.font, "https://www.microsoft.com/link", rightX, 164, MUTED);
		} else {
			graphics.text(this.font, "Browser code. No password is asked.", rightX, 124, MUTED);
		}
		drawStatus(graphics);
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	private void drawStatus(GuiGraphicsExtractor graphics) {
		if (status == null || status.isEmpty()) {
			return;
		}
		int y = 178;
		int bottom = this.height - 32;
		List<FormattedCharSequence> lines = this.font.split(Component.literal(status), rightW);
		for (int i = 0; i < lines.size() && y + this.font.lineHeight <= bottom; i++) {
			graphics.text(this.font, lines.get(i), rightX, y, TEXT);
			y += this.font.lineHeight;
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (mouseX >= listX && mouseX < listX + listW && mouseY >= listTop && mouseY < listBottom) {
			scroll -= (int) Math.round(scrollY * ROW_H);
			layoutRows();
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent == null ? new TitleScreen() : parent);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return true;
	}

	private void loginTyped() {
		String name = typed == null ? "" : typed.trim();
		if (!AltManager.validName(name)) {
			status = "Use 1–16 characters with no spaces.";
			return;
		}
		AltManager.loginOffline(name);
		status = "Signed in as " + name + " (Offline).";
		typed = "";
		queueRebuild();
	}

	private void loginSaved(AltAccount account) {
		if (account.microsoft) {
			if (account.accessToken == null || account.accessToken.isBlank()) {
				status = "That Microsoft sign-in expired. Use Login with Microsoft again.";
				return;
			}
			AltManager.login(account);
			User user = this.minecraft.getUser();
			if (user == null || !account.username.equals(user.getName())) {
				status = "Could not switch to " + account.username + ".";
				return;
			}
			status = "Signed in as " + account.username + " (Microsoft).";
			return;
		}
		AltManager.loginOffline(account.username);
		status = "Signed in as " + account.username + " (Offline).";
		queueRebuild();
	}

	private void delete(AltAccount account) {
		AltManager.accounts().remove(account);
		AltManager.save();
		status = "Removed " + account.username + ".";
		queueRebuild();
	}

	private void startMicrosoft() {
		status = "Starting Microsoft sign-in...";
		AltManager.startMicrosoftDeviceLogin(message -> {
			if (this.minecraft.gui.screen() == this) {
				this.status = message;
			}
		}, () -> {
			if (this.minecraft.gui.screen() == this) {
				queueRebuild();
			}
		});
	}

	private void copyCode() {
		String code = AltManager.userCode();
		if (code.isEmpty()) {
			return;
		}
		this.minecraft.keyboardHandler.setClipboard(code);
		status = "Copied the sign-in code.";
	}

	private void queueRebuild() {
		rebuildQueued = true;
	}

	private void layoutRows() {
		int view = Math.max(0, listBottom - listTop);
		int max = Math.max(0, rows.size() * ROW_H - view);
		if (scroll < 0) {
			scroll = 0;
		}
		if (scroll > max) {
			scroll = max;
		}
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			int y = listTop + 2 + i * ROW_H - scroll;
			boolean shown = y >= listTop && y + 18 <= listBottom;
			row.login.visible = shown;
			row.login.active = shown;
			row.delete.visible = shown;
			row.delete.active = shown;
			row.login.setX(listX + listW - 104);
			row.login.setY(y);
			row.delete.setX(listX + listW - 54);
			row.delete.setY(y);
		}
	}

	private static final class Row {
		private final AltAccount account;
		private final Button login;
		private final Button delete;

		private Row(AltAccount account, Button login, Button delete) {
			this.account = account;
			this.login = login;
			this.delete = delete;
		}
	}
}
