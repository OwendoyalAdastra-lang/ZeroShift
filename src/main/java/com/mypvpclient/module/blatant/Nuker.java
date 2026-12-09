package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.ArmSwing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;

public class Nuker extends Module {
	private final NumberSetting radius = new NumberSetting("Radius", this, 4.0, 2.0, 6.0, 0.5);
	private final BooleanSetting oresOnly = new BooleanSetting("Ores Only", this, false);

	public Nuker() {
		super("Nuker", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically mines nearby blocks within a configurable sphere radius for fast sandbox clearing.");
		addSetting(radius);
		addSetting(oresOnly);
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || player.connection == null || mc.gui.screen() != null) {
			return;
		}
		BlockPos target = nearest(mc, player);
		if (target == null) {
			return;
		}
		player.connection.send(new ServerboundPlayerActionPacket(
				ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, target, Direction.UP));
		player.connection.send(new ServerboundPlayerActionPacket(
				ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, target, Direction.UP));
		ArmSwing.swing(player, InteractionHand.MAIN_HAND);
	}

	private BlockPos nearest(Minecraft mc, LocalPlayer player) {
		BlockPos origin = player.blockPosition();
		int span = Mth.ceil(radius.getValue());
		double limit = radius.getValue() * radius.getValue();
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		for (int x = -span; x <= span; x++) {
			for (int y = -span; y <= span; y++) {
				for (int z = -span; z <= span; z++) {
					if (x * x + y * y + z * z > limit) {
						continue;
					}
					BlockPos pos = origin.offset(x, y, z);
					if (!breaks(mc, player, pos)) {
						continue;
					}
					double distance = player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
					if (distance < bestDistance) {
						best = pos;
						bestDistance = distance;
					}
				}
			}
		}
		return best;
	}

	private boolean breaks(Minecraft mc, LocalPlayer player, BlockPos pos) {
		BlockState state = mc.level.getBlockState(pos);
		if (state.isAir() || state.getDestroyProgress(player, mc.level, pos) <= 0.0f) {
			return false;
		}
		if (!oresOnly.isEnabled()) {
			return true;
		}
		if (state.is(Blocks.OBSIDIAN)) {
			return true;
		}
		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		String path = id.getPath();
		return path.endsWith("_ore") || path.equals("ancient_debris");
	}
}
