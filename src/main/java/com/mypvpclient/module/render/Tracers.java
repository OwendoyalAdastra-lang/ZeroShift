package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class Tracers extends Module {
	private static final int NEAR = 0xFFFF3355;
	private static final int FAR = 0xFF00E5FF;
	private static final float LINE_WIDTH = 1.25f;

	private final NumberSetting maxDistance = new NumberSetting("Max Distance", this, 128.0, 32.0, 256.0, 16.0);
	private boolean hooked;

	public Tracers() {
		super("Tracers", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Draws thin client-side lines from crosshair to nearby players.");
		addSetting(maxDistance);
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		// WorldRenderEvents was removed. BEFORE_GIZMOS runs just before the frame drains gizmos.
		// Opening the level collector here is required; Gizmos.line throws when none is active, including on END_MAIN.
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
			if (!isEnabled()) {
				return;
			}
			Gizmos.TemporaryCollection collection = context.levelRenderer().collectPerFrameRenderThreadGizmos();
			try {
				render(context.levelState().cameraRenderState);
			} finally {
				collection.close();
			}
		});
	}

	private void render(CameraRenderState camera) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || camera == null || !camera.initialized || camera.pos == null) {
			return;
		}

		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 look = Vec3.directionFromRotation(camera.xRot, camera.yRot);
		Vec3 start = camera.pos.add(look.scale(0.5));
		double max = maxDistance.getValue();
		double maxSqr = max * max;

		for (AbstractClientPlayer player : mc.level.players()) {
			if (player == mc.player || player.isSpectator() || !player.isAlive()) {
				continue;
			}
			double x = Mth.lerp(partial, player.xOld, player.getX());
			double y = Mth.lerp(partial, player.yOld, player.getY()) + player.getBbHeight() * 0.5;
			double z = Mth.lerp(partial, player.zOld, player.getZ());
			double dx = x - camera.pos.x;
			double dy = y - camera.pos.y;
			double dz = z - camera.pos.z;
			double distanceSqr = dx * dx + dy * dy + dz * dz;
			if (distanceSqr > maxSqr) {
				continue;
			}
			Vec3 center = new Vec3(x, y, z);
			Gizmos.line(start, center, colorFor(Math.sqrt(distanceSqr), max), LINE_WIDTH).setAlwaysOnTop();
		}
	}

	private static int colorFor(double distance, double max) {
		float t = (float) Mth.clamp(distance / max, 0.0, 1.0);
		int red = Math.round(Mth.lerp(t, (float) ((NEAR >> 16) & 0xFF), (float) ((FAR >> 16) & 0xFF)));
		int green = Math.round(Mth.lerp(t, (float) ((NEAR >> 8) & 0xFF), (float) ((FAR >> 8) & 0xFF)));
		int blue = Math.round(Mth.lerp(t, (float) (NEAR & 0xFF), (float) (FAR & 0xFF)));
		return 0xFF000000 | (red << 16) | (green << 8) | blue;
	}
}
