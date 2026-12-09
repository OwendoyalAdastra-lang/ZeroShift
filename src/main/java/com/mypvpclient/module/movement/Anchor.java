package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class Anchor extends Module {
	private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

	public Anchor() {
		super("Anchor", Category.MOVEMENT, GLFW.GLFW_KEY_N);
		setDescription("Stops horizontal drift over 1x1 safe holes to drop straight in.");
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.player.onGround() || mc.player.isShiftKeyDown()) {
			return;
		}

		BlockPos column = mc.player.blockPosition();
		for (int drop = 0; drop <= 5; drop++) {
			BlockPos cell = column.below(drop);
			if (!mc.level.getBlockState(cell).isAir()) {
				return;
			}
			if (isHole(mc, cell)) {
				Vec3 velocity = mc.player.getDeltaMovement();
				mc.player.setDeltaMovement(0.0, velocity.y, 0.0);
				return;
			}
		}
	}

	private static boolean isHole(Minecraft mc, BlockPos cell) {
		if (!isAnchorBlock(mc.level.getBlockState(cell.below()))) {
			return false;
		}
		for (Direction direction : SIDES) {
			if (!isAnchorBlock(mc.level.getBlockState(cell.relative(direction)))) {
				return false;
			}
		}
		return true;
	}

	private static boolean isAnchorBlock(BlockState state) {
		return state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK);
	}
}
