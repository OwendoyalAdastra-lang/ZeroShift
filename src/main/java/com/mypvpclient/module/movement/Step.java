package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.glfw.GLFW;

public class Step extends Module {
	private final BooleanSetting legitJump = new BooleanSetting("Legit Jump Mode", this, true);
	private final NumberSetting stepHeight = new NumberSetting("Step Height", this, 2.5, 0.6, 4.0, 0.1);
	private double savedStep = -1.0;

	public Step() {
		super("Step", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Helps climb ledges. Legit mode jumps; blatant mode steps up to 4 blocks.");
		addSetting(legitJump);
		addSetting(stepHeight);
	}

	@Override
	public void onEnable() {
		savedStep = -1.0;
		capture(Minecraft.getInstance());
	}

	@Override
	public void onDisable() {
		restore(Minecraft.getInstance());
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return;
		}
		AttributeInstance step = mc.player.getAttribute(Attributes.STEP_HEIGHT);
		if (step == null) {
			return;
		}
		if (savedStep < 0.0) {
			savedStep = step.getBaseValue();
		}
		if (legitJump.isEnabled()) {
			step.setBaseValue(savedStep);
			if (shouldJump(mc)) {
				mc.player.jumpFromGround();
			}
			return;
		}
		step.setBaseValue(stepHeight.getValue());
	}

	private void capture(Minecraft mc) {
		if (mc.player == null) {
			return;
		}
		AttributeInstance step = mc.player.getAttribute(Attributes.STEP_HEIGHT);
		if (step != null) {
			savedStep = step.getBaseValue();
		}
	}

	private void restore(Minecraft mc) {
		if (mc.player == null || savedStep < 0.0) {
			savedStep = -1.0;
			return;
		}
		AttributeInstance step = mc.player.getAttribute(Attributes.STEP_HEIGHT);
		if (step != null) {
			step.setBaseValue(savedStep);
		}
		savedStep = -1.0;
	}

	private static boolean shouldJump(Minecraft mc) {
		if (!mc.player.onGround() || !mc.player.horizontalCollision || mc.player.isShiftKeyDown()) {
			return false;
		}
		if (mc.player.isInWater() || mc.player.isInLava() || mc.player.getAbilities().flying) {
			return false;
		}
		BlockPos front = mc.player.blockPosition().relative(mc.player.getDirection());
		BlockState below = mc.level.getBlockState(front);
		BlockState above = mc.level.getBlockState(front.above());
		VoxelShape shape = below.getCollisionShape(mc.level, front);
		return !shape.isEmpty() && above.getCollisionShape(mc.level, front.above()).isEmpty();
	}
}
