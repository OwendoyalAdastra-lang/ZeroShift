package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class TridentBoost extends Module {
	private final NumberSetting boostMultiplier = new NumberSetting("Boost Multiplier", this, 1.5, 1.0, 8.0, 0.1);
	private final BooleanSetting autoRelease = new BooleanSetting("Auto Release", this, false);
	private boolean wasSpinning;

	public TridentBoost() {
		super("TridentBoost", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Lets you charge and launch Riptide tridents in mid-air or without water/rain.");
		addSetting(boostMultiplier);
		addSetting(autoRelease);
	}

	public static boolean isRiptideSpoofActive(Player player) {
		if (player == null) {
			return false;
		}
		TridentBoost module = ModuleManager.getModule(TridentBoost.class);
		if (module == null || !module.isEnabled()) {
			return false;
		}
		return player.getMainHandItem().is(Items.TRIDENT) || player.getOffhandItem().is(Items.TRIDENT);
	}

	@Override
	public void onDisable() {
		wasSpinning = false;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			wasSpinning = false;
			return;
		}
		if (autoRelease.isEnabled()
				&& mc.gameMode != null
				&& player.isUsingItem()
				&& player.getUseItem().is(Items.TRIDENT)
				&& player.getTicksUsingItem() >= 10) {
			mc.gameMode.releaseUsingItem(player);
		}
		boolean spinning = player.isAutoSpinAttack();
		if (spinning && !wasSpinning) {
			float multiplier = (float) boostMultiplier.getValue();
			Vec3 motion = player.getDeltaMovement();
			player.setDeltaMovement(motion.scale(multiplier));
		}
		wasSpinning = spinning;
	}
}
