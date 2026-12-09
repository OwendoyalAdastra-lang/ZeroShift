package com.mypvpclient.module.trolls;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class ChatSpam extends Module {
	private static final String[] LINES = {
			"Tralalero Tralala",
			"Tung Tung Tung Sahur",
			"Bombardiro Crocodilo",
			"Lirili Larila",
			"Brr Brr Patapim",
			"Chimpanzini Bananini",
			"Boneca Ambalabu",
			"Cappuccino Assassino",
			"Trippi Troppi",
			"Ballerina Cappuccina",
			"Trulimero Trulicina",
			"Bombombini Gusini",
			"La Vaca Saturno Saturnita",
			"Frigo Camelo",
			"Glorbo Fruttodrillo",
			"U Din Din Din Dun",
			"Ta Ta Ta Sahur",
			"Tun Tun Tun Sahur",
			"Tralalero Tralala shark with the shoes",
			"Bombardiro Crocodilo on the drop"
	};

	private final NumberSetting delay = new NumberSetting("Delay Ticks", this, 0.0, 0.0, 40.0, 1.0);
	private int wait;
	private int line;

	public ChatSpam() {
		super("ChatSpam", Category.TROLLS, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Spams Tralalero Tralala and the rest of the brainrot lines in chat.");
		addSetting(delay);
	}

	@Override
	public void onEnable() {
		wait = 0;
		line = 0;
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
		mc.player.connection.sendChat(LINES[line]);
		line = (line + 1) % LINES.length;
		wait = (int) delay.getValue();
	}
}
