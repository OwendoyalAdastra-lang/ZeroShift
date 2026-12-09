package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import org.lwjgl.glfw.GLFW;

/**
 * Watches the tab list. An empty list is ignored so a world change does not
 * look like the staff member left.
 */
public class StaffDetector extends Module {
	private static final int ALERT_LIMIT = 4;
	private static final Pattern RANK = Pattern.compile(
			"(?<![a-z])(owner|administrator|admin|staff|moderator|srmod|jrmod|trialmod|srhelper|jrhelper|helper|mod|manager|developer|dev|operator)(?![a-z])");
	private static final Pattern SECTION = Pattern.compile("(?i)§x(?:§[0-9a-f]){6}|[&§][0-9a-fk-or]");

	private final BooleanSetting alerts = new BooleanSetting("Alerts", this, true);
	private final BooleanSetting disableBlatant = new BooleanSetting("Disable Blatant", this, true);
	private final BooleanSetting disableTrolls = new BooleanSetting("Disable Trolls", this, true);
	private final BooleanSetting checkRanks = new BooleanSetting("Check Ranks", this, true);
	private final BooleanSetting checkGamemode = new BooleanSetting("Check Gamemode", this, true);

	private final Set<String> announced = new LinkedHashSet<>();
	private final List<Module> suspended = new ArrayList<>();

	public StaffDetector() {
		super("StaffDetector", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Warns when a staff rank, spectator, or creative player is on the tab list, and turns blatant modules off.");
		addSetting(alerts);
		addSetting(disableBlatant);
		addSetting(disableTrolls);
		addSetting(checkRanks);
		addSetting(checkGamemode);
	}

	@Override
	public void onEnable() {
		announced.clear();
	}

	@Override
	public void onDisable() {
		announced.clear();
		restore();
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.connection == null) {
			return;
		}
		ClientPacketListener connection = mc.player.connection;
		if (connection.getListedOnlinePlayers().isEmpty()) {
			return;
		}
		List<String> found = findStaff(mc, connection);
		if (found.isEmpty()) {
			if (!announced.isEmpty() && alerts.isEnabled()) {
				mc.player.sendOverlayMessage(Component.literal("[ZeroShift] Staff left the server."));
			}
			announced.clear();
			restore();
			return;
		}
		releaseIfSettingOff();
		holdRisky();
		if (alerts.isEnabled()) {
			alertNew(mc, found);
		}
		announced.clear();
		for (int i = 0; i < found.size(); i++) {
			announced.add(nameOf(found.get(i)));
		}
	}

	private List<String> findStaff(Minecraft mc, ClientPacketListener connection) {
		PlayerInfo self = connection.getPlayerInfo(mc.player.getUUID());
		GameType selfMode = self == null ? null : self.getGameMode();
		String selfName = mc.player.getGameProfile().name();
		List<String> found = new ArrayList<>();
		for (PlayerInfo info : connection.getListedOnlinePlayers()) {
			if (info.getProfile() == null || info.getProfile().name() == null) {
				continue;
			}
			String name = info.getProfile().name();
			if (name.equalsIgnoreCase(selfName)) {
				continue;
			}
			String rank = checkRanks.isEnabled() ? rankIn(info, name) : null;
			String reason = rank;
			if (reason == null && checkGamemode.isEnabled()) {
				reason = gamemodeReason(info.getGameMode(), selfMode);
			}
			if (reason != null) {
				found.add(name + " (" + reason + ")");
			}
		}
		return found;
	}

	private void alertNew(Minecraft mc, List<String> found) {
		List<String> fresh = new ArrayList<>();
		for (int i = 0; i < found.size(); i++) {
			String line = found.get(i);
			if (!announced.contains(nameOf(line))) {
				fresh.add(line);
			}
		}
		int shown = Math.min(fresh.size(), ALERT_LIMIT);
		for (int i = 0; i < shown; i++) {
			mc.player.sendOverlayMessage(Component.literal("[ZeroShift] Staff online: " + fresh.get(i)));
		}
		if (fresh.size() > ALERT_LIMIT) {
			mc.player.sendOverlayMessage(Component.literal("[ZeroShift] Staff online: " + (fresh.size() - ALERT_LIMIT) + " more"));
		}
	}

	private void holdRisky() {
		boolean blatant = disableBlatant.isEnabled();
		boolean trolls = disableTrolls.isEnabled();
		if (!blatant && !trolls) {
			return;
		}
		for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
			Module module = ModuleManager.MODULES.get(i);
			if (module == this || !module.isEnabled() || suspended.contains(module)) {
				continue;
			}
			Category category = module.getCategory();
			boolean hold = (blatant && category == Category.BLATANT) || (trolls && category == Category.TROLLS);
			if (!hold) {
				continue;
			}
			suspended.add(module);
			module.setEnabled(false);
		}
	}

	private void releaseIfSettingOff() {
		boolean blatant = disableBlatant.isEnabled();
		boolean trolls = disableTrolls.isEnabled();
		for (int i = suspended.size() - 1; i >= 0; i--) {
			Module module = suspended.get(i);
			Category category = module.getCategory();
			boolean keep = (blatant && category == Category.BLATANT) || (trolls && category == Category.TROLLS);
			if (keep) {
				continue;
			}
			suspended.remove(i);
			module.setEnabled(true);
		}
	}

	private void restore() {
		for (int i = 0; i < suspended.size(); i++) {
			suspended.get(i).setEnabled(true);
		}
		suspended.clear();
	}

	private static String rankIn(PlayerInfo info, String name) {
		PlayerTeam team = info.getTeam();
		String text = plain(info.getTabListDisplayName());
		if (team != null) {
			text = plain(team.getPlayerPrefix()) + " " + plain(team.getPlayerSuffix()) + " " + team.getName() + " "
					+ plain(team.getDisplayName()) + " " + text;
		}
		text = text.toLowerCase(Locale.ROOT).replaceAll("(?i)(?<![a-z0-9_])" + Pattern.quote(name) + "(?![a-z0-9_])", " ");
		Matcher matcher = RANK.matcher(text);
		if (!matcher.find()) {
			return null;
		}
		return label(matcher.group(1));
	}

	private static String gamemodeReason(GameType mode, GameType selfMode) {
		if (mode == GameType.SPECTATOR) {
			return "Spectator";
		}
		if (mode == GameType.CREATIVE && selfMode != GameType.CREATIVE) {
			return "Creative";
		}
		return null;
	}

	private static String label(String rank) {
		return switch (rank) {
			case "administrator", "admin" -> "Admin";
			case "moderator", "mod" -> "Mod";
			case "srmod" -> "SrMod";
			case "jrmod" -> "JrMod";
			case "trialmod" -> "Trial";
			case "helper" -> "Helper";
			case "srhelper" -> "SrHelper";
			case "jrhelper" -> "JrHelper";
			case "owner" -> "Owner";
			case "staff" -> "Staff";
			case "manager" -> "Manager";
			case "developer", "dev" -> "Dev";
			case "operator" -> "Operator";
			default -> rank;
		};
	}

	private static String plain(Component component) {
		if (component == null) {
			return "";
		}
		return SECTION.matcher(component.getString()).replaceAll("");
	}

	private static String nameOf(String line) {
		int split = line.lastIndexOf(" (");
		if (split < 0) {
			return line;
		}
		return line.substring(0, split);
	}
}
