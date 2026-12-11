package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class StorageESP extends Module {
	private static final int CHEST = 0xFFFF9A1F;
	private static final int SHULKER = 0xFFD24DFF;
	private static final int ENDER = 0xFFFF2BD6;
	private static final int SPAWNER = 0xFF3DDCFF;
	private static final float LINE_WIDTH = 1.5f;

	private final NumberSetting range = new NumberSetting("Range", this, 64.0, 16.0, 128.0, 8.0);
	private final BooleanSetting chests = new BooleanSetting("Chests & Barrels", this, true);
	private final BooleanSetting shulkers = new BooleanSetting("Shulkers", this, true);
	private final BooleanSetting enderChests = new BooleanSetting("Ender Chests", this, true);
	private final BooleanSetting spawners = new BooleanSetting("Spawners", this, true);
	private final List<CachedBox> cached = new ArrayList<>();
	private int cacheChunkX = Integer.MIN_VALUE;
	private int cacheChunkZ = Integer.MIN_VALUE;
	private double cacheRange = Double.NaN;
	private int cacheFlags = -1;
	private int framesSinceScan;
	private boolean hooked;

	public StorageESP() {
		super("StorageESP", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Highlights chests, shulkers, barrels, and spawners through walls.");
		addSetting(range);
		addSetting(chests);
		addSetting(shulkers);
		addSetting(enderChests);
		addSetting(spawners);
	}

	@Override
	public void onDisable() {
		cached.clear();
		framesSinceScan = 10;
	}

	@Override
	public void onEnable() {
		if (hooked) {
			return;
		}
		hooked = true;
		// WorldRenderEvents is gone. END_MAIN has no gizmo collector, so boxes are drawn in BEFORE_GIZMOS.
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
		double max = range.getValue();
		double maxSqr = max * max;
		Vec3 origin = mc.player.position();
		int centerX = mc.player.blockPosition().getX() >> 4;
		int centerZ = mc.player.blockPosition().getZ() >> 4;
		int flags = (chests.isEnabled() ? 1 : 0)
			| (shulkers.isEnabled() ? 2 : 0)
			| (enderChests.isEnabled() ? 4 : 0)
			| (spawners.isEnabled() ? 8 : 0);
		framesSinceScan++;
		if (framesSinceScan >= 10 || centerX != cacheChunkX || centerZ != cacheChunkZ || max != cacheRange || flags != cacheFlags) {
			rescan(mc, max, maxSqr, origin, centerX, centerZ);
			cacheChunkX = centerX;
			cacheChunkZ = centerZ;
			cacheRange = max;
			cacheFlags = flags;
			framesSinceScan = 0;
		}
		for (int i = 0; i < cached.size(); i++) {
			CachedBox box = cached.get(i);
			BlockPos pos = box.pos;
			double dx = pos.getX() + 0.5 - origin.x;
			double dy = pos.getY() + 0.5 - origin.y;
			double dz = pos.getZ() + 0.5 - origin.z;
			if (dx * dx + dy * dy + dz * dz > maxSqr) {
				continue;
			}
			Gizmos.cuboid(pos, GizmoStyle.stroke(box.color, LINE_WIDTH)).setAlwaysOnTop();
		}
	}

	private void rescan(Minecraft mc, double max, double maxSqr, Vec3 origin, int centerX, int centerZ) {
		cached.clear();
		int radius = Mth.ceil(max / 16.0);
		ClientChunkCache chunks = mc.level.getChunkSource();
		for (int chunkX = centerX - radius; chunkX <= centerX + radius; chunkX++) {
			for (int chunkZ = centerZ - radius; chunkZ <= centerZ + radius; chunkZ++) {
				LevelChunk chunk = chunks.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
					if (blockEntity.getBlockState().isAir()) {
						continue;
					}
					int color = colorFor(blockEntity);
					if (color == 0) {
						continue;
					}
					BlockPos pos = blockEntity.getBlockPos();
					double dx = pos.getX() + 0.5 - origin.x;
					double dy = pos.getY() + 0.5 - origin.y;
					double dz = pos.getZ() + 0.5 - origin.z;
					if (dx * dx + dy * dy + dz * dz > maxSqr) {
						continue;
					}
					cached.add(new CachedBox(new BlockPos(pos.getX(), pos.getY(), pos.getZ()), color));
				}
			}
		}
	}

	private int colorFor(BlockEntity blockEntity) {
		if (chests.isEnabled() && (blockEntity instanceof ChestBlockEntity || blockEntity instanceof BarrelBlockEntity)) {
			return CHEST;
		}
		if (shulkers.isEnabled() && blockEntity instanceof ShulkerBoxBlockEntity) {
			return SHULKER;
		}
		if (enderChests.isEnabled() && blockEntity instanceof EnderChestBlockEntity) {
			return ENDER;
		}
		if (spawners.isEnabled() && (blockEntity instanceof SpawnerBlockEntity || blockEntity instanceof TrialSpawnerBlockEntity)) {
			return SPAWNER;
		}
		return 0;
	}

	private static final class CachedBox {
		private final BlockPos pos;
		private final int color;

		private CachedBox(BlockPos pos, int color) {
			this.pos = pos;
			this.color = color;
		}
	}
}
