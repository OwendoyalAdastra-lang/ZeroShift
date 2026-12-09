package com.mypvpclient.module.blatant;

import com.mypvpclient.mixin.ChatScreenAccessor;
import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.util.ClientKeys;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class CoordTP extends Module {
	private static final int MAX_ROWS = 8;
	private static final int ROW_HEIGHT = 14;
	private static final int CARD_X = 4;
	private static final int CARD_FILL = 0xDD121218;
	private static final int CARD_BORDER = 0xFF00E5FF;
	private static final int ROW_TEXT = 0xFFEEEEEE;
	private static final int ROW_HIGHLIGHT = 0xFF00E5FF;
	private static final int ROW_HIGHLIGHT_FILL = 0xFF1A2E34;
	private static final double MAX_STEP = 9.5;
	private static final double TICK_LIMIT = 90.0;
	private static final double CRUISE_Y = 160.0;
	private static final double NETHER_CRUISE_Y = 120.0;

	private final NumberSetting stepSize = new NumberSetting("Step Size", this, 8.5, 4.0, 9.5, 0.5);
	private final NumberSetting packetsPerTick = new NumberSetting("Packets Per Tick", this, 9.0, 1.0, 12.0, 1.0);
	private final BooleanSetting useTpIfOp = new BooleanSetting("Use /tp If OP", this, true);
	private final BooleanSetting playerDropdown = new BooleanSetting("Player Dropdown", this, true);

	private double activeTargetX;
	private double activeTargetY;
	private double activeTargetZ;
	private boolean isTeleporting;
	private String activeLabel = "";
	private boolean awaitSurface;
	private double surfaceX;
	private double surfaceZ;
	private ClientLevel travelLevel;

	public CoordTP() {
		super("CoordTP", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Type .tp <x> <y> <z> or .tp <player> in chat with a live player dropdown. .tp stop cancels a long trip.");
		addSetting(stepSize);
		addSetting(packetsPerTick);
		addSetting(useTpIfOp);
		addSetting(playerDropdown);
	}

	/**
	 * Screen-scoped listeners are recreated on init and resize, so AFTER_INIT is the right place to attach them.
	 * 26.2 has no ScreenEvents.afterRender; afterForeground draws above the chat widgets.
	 * allow* runs before ChatScreen, so Tab and row clicks are not taken by command suggestions or chat history.
	 */
	public static void hookChatScreen(ChatScreen screen) {
		ScreenEvents.afterForeground(screen).register(CoordTP::afterForeground);
		ScreenMouseEvents.afterMouseClick(screen).register(CoordTP::afterMouseClick);
		ScreenKeyboardEvents.afterKeyPress(screen).register(CoordTP::afterKeyPress);
		ScreenMouseEvents.allowMouseClick(screen).register(CoordTP::allowMouseClick);
		ScreenKeyboardEvents.allowKeyPress(screen).register(CoordTP::allowKeyPress);
	}

	public void teleportTo(double targetX, double targetY, double targetZ, String label) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || player.connection == null) {
			return;
		}
		if (useTpIfOp.isEnabled() && player.permissions() != null
				&& player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
			cancelTravel();
			player.connection.sendCommand(String.format(Locale.US, "tp @s %.4f %.4f %.4f", targetX, targetY, targetZ));
			player.sendOverlayMessage(Component.literal("[ZeroShift] Teleported to " + label));
			return;
		}
		queueTeleport(mc, targetX, targetY, targetZ, label, false);
	}

	@Override
	public void onDisable() {
		cancelTravel();
	}

	@Override
	public void onTick() {
		if (!isTeleporting) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || player.connection == null || mc.level == null || mc.level != travelLevel) {
			cancelTravel();
			return;
		}
		double step = clampedStep();
		int packets = Math.max(1, (int) packetsPerTick.getValue());
		double used = 0.0;
		for (int sent = 0; sent < packets; sent++) {
			double room = TICK_LIMIT - used;
			if (room <= 1.0E-3) {
				break;
			}
			if (awaitSurface
					&& columnLoaded(mc, surfaceX, surfaceZ)
					&& horizontalDistance(player, surfaceX, surfaceZ) <= step) {
				lockSurface(mc);
			}
			boolean finalGoal = !awaitSurface;
			double goalX;
			double goalY;
			double goalZ;
			if (finalGoal) {
				goalX = activeTargetX;
				goalY = activeTargetY;
				goalZ = activeTargetZ;
			} else {
				double cruise = cruiseAltitude(mc);
				if (Math.abs(player.getY() - cruise) > 0.5) {
					goalX = player.getX();
					goalY = cruise;
					goalZ = player.getZ();
				} else {
					goalX = surfaceX;
					goalY = cruise;
					goalZ = surfaceZ;
				}
			}
			double dx = goalX - player.getX();
			double dy = goalY - player.getY();
			double dz = goalZ - player.getZ();
			double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (distance <= 1.0E-4) {
				if (finalGoal) {
					moveStep(player, activeTargetX, activeTargetY, activeTargetZ);
					arrive(player);
				}
				return;
			}
			double hop = Math.min(step, room - 1.0E-3);
			if (hop <= 1.0E-4) {
				break;
			}
			double nextX;
			double nextY;
			double nextZ;
			if (distance <= hop) {
				nextX = goalX;
				nextY = goalY;
				nextZ = goalZ;
			} else {
				double scale = hop / distance;
				nextX = player.getX() + dx * scale;
				nextY = player.getY() + dy * scale;
				nextZ = player.getZ() + dz * scale;
			}
			double moved = Math.sqrt(
					(nextX - player.getX()) * (nextX - player.getX())
							+ (nextY - player.getY()) * (nextY - player.getY())
							+ (nextZ - player.getZ()) * (nextZ - player.getZ()));
			moveStep(player, nextX, nextY, nextZ);
			used += moved;
			if (finalGoal && distance <= hop) {
				arrive(player);
				return;
			}
		}
	}

	/** @return false when the message must not be sent to public chat */
	public boolean handleChatCommand(String message) {
		if (!isEnabled()) {
			return true;
		}
		String args = arguments(message);
		if (args == null) {
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return false;
		}
		if (args.equalsIgnoreCase("stop")) {
			if (isTeleporting) {
				cancelTravel();
				mc.player.sendOverlayMessage(Component.literal("[ZeroShift] Teleport stopped"));
			} else {
				mc.player.sendOverlayMessage(Component.literal("[ZeroShift] No teleport in progress"));
			}
			return false;
		}
		if (!args.isEmpty()) {
			AbstractClientPlayer target = findPlayer(mc, args);
			if (target != null) {
				teleportTo(target.getX(), target.getY(), target.getZ(), target.getName().getString());
				return false;
			}
			if (teleportCoordinates(mc, args)) {
				return false;
			}
		}
		mc.player.sendOverlayMessage(Component.literal("[ZeroShift] Usage: .tp <x> <y> <z>, .tp <x> <z>, .tp <player>, or .tp stop"));
		return false;
	}

	private boolean teleportCoordinates(Minecraft mc, String args) {
		String[] parts = args.split("\\s+");
		if (parts.length != 2 && parts.length != 3) {
			return false;
		}
		try {
			double x = Double.parseDouble(parts[0]);
			double z;
			if (parts.length == 3) {
				double y = Double.parseDouble(parts[1]);
				z = Double.parseDouble(parts[2]);
				teleportTo(x, y, z, String.format(Locale.US, "%.1f, %.1f, %.1f", x, y, z));
				return true;
			}
			z = Double.parseDouble(parts[1]);
			if (columnLoaded(mc, x, z)) {
				double y = loadedSurfaceY(mc, x, z);
				teleportTo(x, y, z, String.format(Locale.US, "%.1f, %.1f, %.1f", x, y, z));
			} else {
				double cruise = cruiseAltitude(mc);
				queueTeleport(mc, x, cruise, z, String.format(Locale.US, "%.1f, %.1f", x, z), true);
			}
			return true;
		} catch (NumberFormatException ignored) {
			return false;
		}
	}

	private void queueTeleport(Minecraft mc, double x, double y, double z, String label, boolean waitForSurface) {
		activeTargetX = x;
		activeTargetY = y;
		activeTargetZ = z;
		activeLabel = label;
		isTeleporting = true;
		awaitSurface = waitForSurface;
		surfaceX = x;
		surfaceZ = z;
		travelLevel = mc.level;
		if (mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal("[ZeroShift] Teleporting to " + label));
		}
	}

	private void lockSurface(Minecraft mc) {
		activeTargetX = surfaceX;
		activeTargetZ = surfaceZ;
		activeTargetY = loadedSurfaceY(mc, surfaceX, surfaceZ);
		activeLabel = String.format(Locale.US, "%.1f, %.1f, %.1f", activeTargetX, activeTargetY, activeTargetZ);
		awaitSurface = false;
	}

	private void moveStep(LocalPlayer player, double x, double y, double z) {
		player.connection.send(new ServerboundMovePlayerPacket.Pos(x, y, z, true, false));
		player.setPos(x, y, z);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
	}

	private void arrive(LocalPlayer player) {
		String label = activeLabel;
		cancelTravel();
		player.sendOverlayMessage(Component.literal("[ZeroShift] Arrived at " + label));
	}

	private void cancelTravel() {
		isTeleporting = false;
		awaitSurface = false;
		travelLevel = null;
	}

	private double clampedStep() {
		double step = stepSize.getValue();
		if (step > MAX_STEP) {
			return MAX_STEP;
		}
		if (step < 0.5) {
			return 0.5;
		}
		return step;
	}

	private static double cruiseAltitude(Minecraft mc) {
		if (mc.level != null && Level.NETHER.equals(mc.level.dimension())) {
			return NETHER_CRUISE_Y;
		}
		return CRUISE_Y;
	}

	private static boolean columnLoaded(Minecraft mc, double x, double z) {
		int blockX = Mth.floor(x);
		int blockZ = Mth.floor(z);
		return mc.level.hasChunk(SectionPos.blockToSectionCoord(blockX), SectionPos.blockToSectionCoord(blockZ));
	}

	/** Heightmap Y is the first air block above the surface, which is where the player stands. */
	private static double loadedSurfaceY(Minecraft mc, double x, double z) {
		return mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
	}

	private static double horizontalDistance(LocalPlayer player, double x, double z) {
		double dx = player.getX() - x;
		double dz = player.getZ() - z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	private static AbstractClientPlayer findPlayer(Minecraft mc, String query) {
		String needle = query.toLowerCase(Locale.ROOT);
		AbstractClientPlayer closest = null;
		double closestDistance = Double.MAX_VALUE;
		for (AbstractClientPlayer other : mc.level.players()) {
			if (other == mc.player) {
				continue;
			}
			String lower = other.getName().getString().toLowerCase(Locale.ROOT);
			if (lower.equals(needle)) {
				return other;
			}
			if (!lower.startsWith(needle) && !lower.contains(needle)) {
				continue;
			}
			double distance = other.distanceTo(mc.player);
			if (distance < closestDistance) {
				closestDistance = distance;
				closest = other;
			}
		}
		return closest;
	}

	private static void afterForeground(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tickDelta) {
		Dropdown dropdown = dropdown(screen);
		if (dropdown == null) {
			return;
		}
		int x = dropdown.x;
		int y = dropdown.y;
		int width = dropdown.width;
		int height = dropdown.rows * ROW_HEIGHT;
		graphics.fill(x, y, x + width, y + height, CARD_FILL);
		graphics.fill(x, y, x + width, y + 1, CARD_BORDER);
		graphics.fill(x, y + height - 1, x + width, y + height, CARD_BORDER);
		graphics.fill(x, y, x + 1, y + height, CARD_BORDER);
		graphics.fill(x + width - 1, y, x + width, y + height, CARD_BORDER);

		int hovered = dropdown.rowAt(mouseX, mouseY);
		int highlighted = hovered >= 0 ? hovered : 0;
		Font font = screen.getFont();
		for (int i = 0; i < dropdown.rows; i++) {
			int rowY = y + i * ROW_HEIGHT;
			boolean selected = i == highlighted;
			if (selected) {
				graphics.fill(x + 1, rowY + (i == 0 ? 1 : 0), x + width - 1, rowY + ROW_HEIGHT - (i == dropdown.rows - 1 ? 1 : 0), ROW_HIGHLIGHT_FILL);
			}
			AbstractClientPlayer player = dropdown.players.get(i);
			int meters = Math.round(player.distanceTo(Minecraft.getInstance().player));
			String line = player.getName().getString() + "  [" + meters + "m]";
			graphics.text(font, line, x + 6, rowY + 3, selected ? ROW_HIGHLIGHT : ROW_TEXT);
		}
	}

	private static boolean afterMouseClick(Screen screen, MouseButtonEvent event, boolean handled) {
		if (selectRow(screen, event)) {
			return true;
		}
		return handled;
	}

	/** @return false to keep ChatScreen from also handling the click */
	private static boolean allowMouseClick(Screen screen, MouseButtonEvent event) {
		return !selectRow(screen, event);
	}

	private static void afterKeyPress(Screen screen, KeyEvent event) {
		completeTop(screen, event);
	}

	/** @return false to keep command suggestions from consuming Tab */
	private static boolean allowKeyPress(Screen screen, KeyEvent event) {
		return !completeTop(screen, event);
	}

	private static boolean selectRow(Screen screen, MouseButtonEvent event) {
		if (ClientKeys.toGlfwButton(event.button()) != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			return false;
		}
		Dropdown dropdown = dropdown(screen);
		if (dropdown == null) {
			return false;
		}
		int row = dropdown.rowAt(event.x(), event.y());
		if (row < 0) {
			return false;
		}
		fillName((ChatScreen) screen, dropdown.players.get(row).getName().getString());
		return true;
	}

	private static boolean completeTop(Screen screen, KeyEvent event) {
		if (ClientKeys.toGlfwKey(event.key()) != GLFW.GLFW_KEY_TAB) {
			return false;
		}
		Dropdown dropdown = dropdown(screen);
		if (dropdown == null || dropdown.players.isEmpty()) {
			return false;
		}
		fillName((ChatScreen) screen, dropdown.players.get(0).getName().getString());
		return true;
	}

	private static void fillName(ChatScreen screen, String name) {
		EditBox input = ((ChatScreenAccessor) screen).getInput();
		if (input == null) {
			return;
		}
		String value = ".tp " + name;
		input.setValue(value);
		input.setCursorPosition(value.length());
		screen.setFocused(input);
		input.setFocused(true);
	}

	private static Dropdown dropdown(Screen screen) {
		if (!(screen instanceof ChatScreen chat)) {
			return null;
		}
		CoordTP module = ModuleManager.getModule(CoordTP.class);
		if (module == null || !module.isEnabled() || !module.playerDropdown.isEnabled()) {
			return null;
		}
		EditBox input = ((ChatScreenAccessor) chat).getInput();
		if (input == null) {
			return null;
		}
		String query = arguments(input.getValue());
		if (query == null) {
			return null;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return null;
		}
		List<AbstractClientPlayer> players = filterPlayers(mc, query);
		if (players.isEmpty()) {
			return null;
		}
		Font font = chat.getFont();
		int width = 120;
		for (int i = 0; i < players.size(); i++) {
			AbstractClientPlayer player = players.get(i);
			int meters = Math.round(player.distanceTo(mc.player));
			String line = player.getName().getString() + "  [" + meters + "m]";
			width = Math.max(width, font.width(line) + 12);
		}
		width = Math.min(width, Math.max(120, chat.width - 8));
		int height = players.size() * ROW_HEIGHT;
		int y = chat.height - 20 - height;
		return new Dropdown(CARD_X, y, width, players);
	}

	private static List<AbstractClientPlayer> filterPlayers(Minecraft mc, String query) {
		String needle = query.toLowerCase(Locale.ROOT);
		List<AbstractClientPlayer> matches = new ArrayList<>();
		for (AbstractClientPlayer other : mc.level.players()) {
			if (other == mc.player) {
				continue;
			}
			String lower = other.getName().getString().toLowerCase(Locale.ROOT);
			if (needle.isEmpty() || lower.contains(needle)) {
				matches.add(other);
			}
		}
		matches.sort((left, right) -> {
			boolean leftPrefix = left.getName().getString().toLowerCase(Locale.ROOT).startsWith(needle);
			boolean rightPrefix = right.getName().getString().toLowerCase(Locale.ROOT).startsWith(needle);
			if (leftPrefix != rightPrefix) {
				return leftPrefix ? -1 : 1;
			}
			return Double.compare(left.distanceTo(mc.player), right.distanceTo(mc.player));
		});
		if (matches.size() > MAX_ROWS) {
			return new ArrayList<>(matches.subList(0, MAX_ROWS));
		}
		return matches;
	}

	/** Text after a leading ".tp ". Null when this is not the CoordTP chat command. */
	private static String arguments(String message) {
		if (message == null || message.length() < 4) {
			return null;
		}
		if (!message.regionMatches(true, 0, ".tp", 0, 3)) {
			return null;
		}
		if (!Character.isWhitespace(message.charAt(3))) {
			return null;
		}
		return message.substring(4).trim();
	}

	private static final class Dropdown {
		private final int x;
		private final int y;
		private final int width;
		private final List<AbstractClientPlayer> players;
		private final int rows;

		private Dropdown(int x, int y, int width, List<AbstractClientPlayer> players) {
			this.x = x;
			this.y = y;
			this.width = width;
			this.players = players;
			this.rows = players.size();
		}

		private int rowAt(double mouseX, double mouseY) {
			if (mouseX < x || mouseX >= x + width || mouseY < y || mouseY >= y + rows * ROW_HEIGHT) {
				return -1;
			}
			int row = (int) ((mouseY - y) / ROW_HEIGHT);
			if (row < 0 || row >= rows) {
				return -1;
			}
			return row;
		}
	}
}
