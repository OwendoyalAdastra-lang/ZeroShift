package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class AirWalk extends Module {
	private final NumberSetting hop = new NumberSetting("Hop", this, 0.42, 0.30, 0.50, 0.02);

	public AirWalk() {
		super("AirWalk", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Maintains horizontal altitude in mid-air so the player can walk and jump across open gaps.");
		addSetting(hop);
	}

	@Override
	public void onPreTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || player.isShiftKeyDown() || player.onGround() || mc.options == null) {
			return;
		}
		Vec3 velocity = player.getDeltaMovement();
		double vertical = mc.options.keyJump.isDown() ? hop.getValue() : 0.0;
		player.setDeltaMovement(velocity.x, vertical, velocity.z);
		player.setOnGround(true);
		player.resetFallDistance();
	}
}
