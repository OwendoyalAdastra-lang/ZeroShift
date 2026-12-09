package com.mypvpclient.module.combat;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

public class AntiBot extends Module {
	public AntiBot() {
		super("AntiBot", Category.COMBAT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Filters out server anti-cheat NPC bots from combat modules.");
	}

	public static boolean filtering() {
		AntiBot module = ModuleManager.getModule(AntiBot.class);
		return module != null && module.isEnabled();
	}

	public static boolean isBot(Entity entity) {
		if (!(entity instanceof Player player)) {
			return false;
		}
		if (player.tickCount < 10) {
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null) {
			return false;
		}
		return mc.getConnection().getPlayerInfo(player.getUUID()) == null;
	}
}
