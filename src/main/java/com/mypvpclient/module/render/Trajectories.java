package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class Trajectories extends Module {
	private static final int COLOR = 0xFF00E5FF;
	private static final float WIDTH = 1.5f;
	private static final int MAX_STEPS = 160;

	private boolean hooked;

	public Trajectories() {
		super("Trajectories", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Draws a predicted 3D landing arc for bows, pearls, and potions.");
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
			if (!isEnabled()) {
				return;
			}
			Gizmos.TemporaryCollection collection = context.levelRenderer().collectPerFrameRenderThreadGizmos();
			try {
				render();
			} finally {
				collection.close();
			}
		});
	}

	private void render() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return;
		}
		Shot shot = shotFor(mc.player.getMainHandItem(), mc.player);
		if (shot == null) {
			shot = shotFor(mc.player.getOffhandItem(), mc.player);
		}
		if (shot == null) {
			return;
		}

		Vec3 pos = mc.player.getEyePosition();
		Vec3 velocity = mc.player.getLookAngle().scale(shot.speed);
		for (int step = 0; step < MAX_STEPS; step++) {
			Vec3 next = pos.add(velocity);
			BlockHitResult hit = mc.level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
			if (hit.getType() == HitResult.Type.BLOCK) {
				Gizmos.line(pos, hit.getLocation(), COLOR, WIDTH).setAlwaysOnTop();
				return;
			}
			Gizmos.line(pos, next, COLOR, WIDTH).setAlwaysOnTop();
			pos = next;
			if (pos.y < -64.0) {
				return;
			}
			velocity = velocity.scale(shot.drag).add(0.0, -shot.gravity, 0.0);
		}
	}

	private static Shot shotFor(ItemStack stack, net.minecraft.world.entity.LivingEntity user) {
		if (stack.isEmpty()) {
			return null;
		}
		if (stack.getItem() instanceof BowItem) {
			float power = user.isUsingItem() && user.getUseItem() == stack ? BowItem.getPowerForTime(user.getTicksUsingItem()) : 1.0f;
			if (power < 0.1f) {
				power = 1.0f;
			}
			return new Shot(power * 3.0, 0.05, 0.99);
		}
		if (stack.getItem() instanceof CrossbowItem) {
			return new Shot(3.15, 0.05, 0.99);
		}
		if (stack.getItem() instanceof EnderpearlItem) {
			return new Shot(EnderpearlItem.PROJECTILE_SHOOT_POWER, 0.03, 0.99);
		}
		if (stack.getItem() instanceof SnowballItem) {
			return new Shot(SnowballItem.PROJECTILE_SHOOT_POWER, 0.03, 0.99);
		}
		if (stack.getItem() instanceof SplashPotionItem || stack.getItem() == Items.SPLASH_POTION) {
			return new Shot(SplashPotionItem.PROJECTILE_SHOOT_POWER, 0.05, 0.99);
		}
		return null;
	}

	private record Shot(double speed, double gravity, double drag) {
	}
}
