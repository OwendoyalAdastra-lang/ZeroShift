package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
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

	private final NumberSetting steps = new NumberSetting("Steps", this, 160.0, 40.0, 240.0, 10.0);
	private final NumberSetting lineWidth = new NumberSetting("Line Width", this, 1.5, 0.5, 4.0, 0.5);
	private final BooleanSetting bows = new BooleanSetting("Bows", this, true);
	private final BooleanSetting pearls = new BooleanSetting("Pearls", this, true);
	private final BooleanSetting potions = new BooleanSetting("Potions", this, true);
	private final BooleanSetting snowballs = new BooleanSetting("Snowballs", this, true);
	private boolean hooked;

	public Trajectories() {
		super("Trajectories", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Draws a predicted 3D landing arc for bows, pearls, and potions.");
		addSetting(steps);
		addSetting(lineWidth);
		addSetting(bows);
		addSetting(pearls);
		addSetting(potions);
		addSetting(snowballs);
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
		int maxSteps = (int) steps.getValue();
		float width = (float) lineWidth.getValue();
		for (int step = 0; step < maxSteps; step++) {
			Vec3 next = pos.add(velocity);
			BlockHitResult hit = mc.level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
			if (hit.getType() == HitResult.Type.BLOCK) {
				Gizmos.line(pos, hit.getLocation(), COLOR, width).setAlwaysOnTop();
				return;
			}
			Gizmos.line(pos, next, COLOR, width).setAlwaysOnTop();
			pos = next;
			if (pos.y < -64.0) {
				return;
			}
			velocity = velocity.scale(shot.drag).add(0.0, -shot.gravity, 0.0);
		}
	}

	private Shot shotFor(ItemStack stack, net.minecraft.world.entity.LivingEntity user) {
		if (stack.isEmpty()) {
			return null;
		}
		if (stack.getItem() instanceof BowItem) {
			if (!bows.isEnabled()) {
				return null;
			}
			float power = user.isUsingItem() && user.getUseItem() == stack ? BowItem.getPowerForTime(user.getTicksUsingItem()) : 1.0f;
			if (power < 0.1f) {
				power = 1.0f;
			}
			return new Shot(power * 3.0, 0.05, 0.99);
		}
		if (stack.getItem() instanceof CrossbowItem) {
			if (!bows.isEnabled()) {
				return null;
			}
			return new Shot(3.15, 0.05, 0.99);
		}
		if (stack.getItem() instanceof EnderpearlItem) {
			if (!pearls.isEnabled()) {
				return null;
			}
			return new Shot(EnderpearlItem.PROJECTILE_SHOOT_POWER, 0.03, 0.99);
		}
		if (stack.getItem() instanceof SnowballItem) {
			if (!snowballs.isEnabled()) {
				return null;
			}
			return new Shot(SnowballItem.PROJECTILE_SHOOT_POWER, 0.03, 0.99);
		}
		if (stack.getItem() instanceof SplashPotionItem || stack.getItem() == Items.SPLASH_POTION) {
			if (!potions.isEnabled()) {
				return null;
			}
			return new Shot(SplashPotionItem.PROJECTILE_SHOOT_POWER, 0.05, 0.99);
		}
		return null;
	}

	private record Shot(double speed, double gravity, double drag) {
	}
}
