package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

public class BlockOverlay extends Module {
	private static final int COLOR = 0xFF00E5FF;

	private boolean hooked;

	public BlockOverlay() {
		super("BlockOverlay", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Highlights the block under your crosshair with a cyan outline.");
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
			Minecraft mc = Minecraft.getInstance();
			if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
				return;
			}
			Gizmos.TemporaryCollection collection = context.levelRenderer().collectPerFrameRenderThreadGizmos();
			try {
				Gizmos.cuboid(hit.getBlockPos(), GizmoStyle.stroke(COLOR, 1.5f)).setAlwaysOnTop();
			} finally {
				collection.close();
			}
		});
	}
}
