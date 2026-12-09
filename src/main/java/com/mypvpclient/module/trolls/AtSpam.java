package com.mypvpclient.module.trolls;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.lwjgl.glfw.GLFW;

/**
 * Sends public chat mentions. A server only pings if its chat plugin treats the name as a mention.
 */
public class AtSpam extends Module {
	private static final int MAX_CHAT = 256;
	private static final String SELF = "@AdAstra2030";

	private final NumberSetting delay = new NumberSetting("Delay Ticks", this, 0.0, 0.0, 40.0, 1.0);
	private int wait;
	private int cursor;

	public AtSpam() {
		super("AtSpam", Category.TROLLS, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Keeps pinging @everyone, @all, @AdAstra2030, and every name on the tab list.");
		addSetting(delay);
	}

	@Override
	public void onEnable() {
		wait = 0;
		cursor = 0;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.connection == null || mc.gui.screen() != null) {
			return;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		String message = nextMessage(mentions(mc));
		if (!message.isEmpty()) {
			mc.player.connection.sendChat(message);
		}
		wait = (int) delay.getValue();
	}

	private static List<String> mentions(Minecraft mc) {
		List<String> tokens = new ArrayList<>();
		tokens.add("@everyone");
		tokens.add("@all");
		tokens.add("@a");
		tokens.add(SELF);
		if (mc.player.connection == null) {
			return tokens;
		}
		for (PlayerInfo info : mc.player.connection.getListedOnlinePlayers()) {
			if (info.getProfile() == null || info.getProfile().name() == null) {
				continue;
			}
			String name = info.getProfile().name().trim();
			if (name.isEmpty()) {
				continue;
			}
			String token = "@" + name;
			if (!containsIgnoreCase(tokens, token)) {
				tokens.add(token);
			}
		}
		return tokens;
	}

	private String nextMessage(List<String> tokens) {
		if (tokens.isEmpty()) {
			return "@everyone @all " + SELF;
		}
		StringBuilder line = new StringBuilder();
		int guard = 0;
		while (guard < tokens.size()) {
			String token = tokens.get(cursor);
			int extra = token.length() + (line.isEmpty() ? 0 : 1);
			if (line.length() + extra > MAX_CHAT) {
				if (!line.isEmpty()) {
					break;
				}
				cursor = (cursor + 1) % tokens.size();
				guard++;
				continue;
			}
			if (!line.isEmpty()) {
				line.append(' ');
			}
			line.append(token);
			cursor = (cursor + 1) % tokens.size();
			guard++;
			if (cursor == 0 && line.length() > 0 && guard >= tokens.size()) {
				break;
			}
		}
		return line.toString();
	}

	private static boolean containsIgnoreCase(List<String> tokens, String token) {
		for (int i = 0; i < tokens.size(); i++) {
			if (tokens.get(i).equalsIgnoreCase(token)) {
				return true;
			}
		}
		return false;
	}
}
