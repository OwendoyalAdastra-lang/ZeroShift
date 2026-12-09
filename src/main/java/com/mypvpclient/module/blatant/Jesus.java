package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class Jesus extends Module {
	public Jesus() {
		super("Jesus", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Lets you walk across water and lava surfaces like solid ground.");
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.player.isShiftKeyDown() || mc.player.getAbilities().flying || mc.player.isPassenger()) {
			return;
		}
		BlockPos feet = mc.player.blockPosition();
		if (!isSurface(mc, feet) && !isSurface(mc, feet.below())) {
			return;
		}
		Vec3 velocity = mc.player.getDeltaMovement();
		mc.player.setDeltaMovement(velocity.x, 0.0, velocity.z);
	}

	private static boolean isSurface(Minecraft mc, BlockPos pos) {
		FluidState fluid = mc.level.getFluidState(pos);
		if (fluid.isEmpty()) {
			return false;
		}
		if (!mc.level.getFluidState(pos.above()).isEmpty()) {
			return false;
		}
		BlockState below = mc.level.getBlockState(pos.below());
		return below.isSolid() || !below.getFluidState().isEmpty();
	}
}
