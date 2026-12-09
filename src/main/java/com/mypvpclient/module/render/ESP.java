package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

public class ESP extends Module {
	private final BooleanSetting players = new BooleanSetting("Players", this, true);
	private final BooleanSetting crystals = new BooleanSetting("Crystals", this, true);

	public ESP() {
		super("ESP", Category.RENDER, GLFW.GLFW_KEY_X);
		setDescription("Highlights players and End Crystals through walls.");
		addSetting(players);
		addSetting(crystals);
	}

	public boolean shouldHighlight(Entity entity) {
		if (!isEnabled() || entity == null || entity == Minecraft.getInstance().player) {
			return false;
		}
		return (players.isEnabled() && entity instanceof Player) || (crystals.isEnabled() && entity instanceof EndCrystal);
	}
}
