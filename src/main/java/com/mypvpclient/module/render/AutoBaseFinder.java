package com.mypvpclient.module.render;

import com.mypvpclient.config.ClientEdition;
import com.mypvpclient.module.Module;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Reads chunks the client already has. It never walks, mines, breaks, opens, or drops items.
 */
public class AutoBaseFinder extends Module {
	private static final int SCAN_INTERVAL = 20;
	private static final int CHUNK_RADIUS = 6;
	private static final int CLUSTER_RANGE = 24;
	private static final int MIN_STORAGE = 4;
	private static final int ITEM_RANGE = 48;
	private static final int POINTER_RANGE = 48;
	private static final int CHAT_BUDGET = 4;
	private static final double POINTER_SPEED_SQR = 0.0015;
	private static final double POINTER_STEP_SQR = 0.25;
	private static final int STORAGE_COLOR = 0xFF00E5FF;
	private static final int SIGN_COLOR = 0xFFFFD36A;
	private static final int ITEM_COLOR = 0xFFFF6B3D;
	private static final float LINE_WIDTH = 2.0f;
	private static final Set<String> MOB_DROPS = Set.of(
			"rotten_flesh", "bone", "arrow", "string", "spider_eye", "gunpowder", "gold_nugget",
			"leather", "feather", "chicken", "beef", "porkchop", "mutton", "cod", "salmon",
			"pufferfish", "tropical_fish", "slime_ball", "ink_sac", "glow_ink_sac", "stick", "bowl",
			"wheat_seeds", "beetroot_seeds", "melon_seeds", "pumpkin_seeds", "phantom_membrane");

	private final Set<Long> announcedBlocks = new HashSet<>();
	private final Set<Integer> announcedItems = new HashSet<>();
	private final Map<Integer, Vec3> previousItems = new HashMap<>();
	private volatile List<Mark> visible = List.of();
	private ClientLevel lastLevel;
	private boolean hooked;
	private int ticks;
	private int messagesThisScan;

	public AutoBaseFinder() {
		super("AutoBaseFinder", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN, ClientEdition.active() == ClientEdition.DONUT);
		setDescription("Marks signs, storage clusters, and dropped items in loaded chunks. It only locates and notifies.");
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
				draw(visible);
			} finally {
				collection.close();
			}
		});
	}

	@Override
	public void onDisable() {
		visible = List.of();
	}

	@Override
	public void onTick() {
		if (++ticks < SCAN_INTERVAL) {
			return;
		}
		ticks = 0;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			visible = List.of();
			return;
		}
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			announcedBlocks.clear();
			announcedItems.clear();
			previousItems.clear();
			visible = List.of();
		}
		messagesThisScan = 0;
		List<Mark> marks = new ArrayList<>();
		List<BlockPos> storage = new ArrayList<>();
		List<SignBlockEntity> signs = new ArrayList<>();
		collectBlocks(mc, storage, signs);
		markStorage(mc, storage, marks);
		markSigns(mc, signs, marks);
		markItems(mc, marks);
		visible = List.copyOf(marks);
	}

	private void collectBlocks(Minecraft mc, List<BlockPos> storage, List<SignBlockEntity> signs) {
		BlockPos origin = mc.player.blockPosition();
		int centerX = origin.getX() >> 4;
		int centerZ = origin.getZ() >> 4;
		ClientChunkCache chunks = mc.level.getChunkSource();
		for (int chunkX = centerX - CHUNK_RADIUS; chunkX <= centerX + CHUNK_RADIUS; chunkX++) {
			for (int chunkZ = centerZ - CHUNK_RADIUS; chunkZ <= centerZ + CHUNK_RADIUS; chunkZ++) {
				LevelChunk chunk = chunks.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
					if (blockEntity.getBlockState().isAir()) {
						continue;
					}
					if (blockEntity instanceof SignBlockEntity sign) {
						signs.add(sign);
					} else if (isStorage(blockEntity)) {
						storage.add(blockEntity.getBlockPos());
					}
				}
			}
		}
	}

	private static boolean isStorage(BlockEntity blockEntity) {
		return blockEntity instanceof ChestBlockEntity
				|| blockEntity instanceof BarrelBlockEntity
				|| blockEntity instanceof ShulkerBoxBlockEntity
				|| blockEntity instanceof HopperBlockEntity
				|| blockEntity instanceof AbstractFurnaceBlockEntity
				|| blockEntity instanceof CrafterBlockEntity;
	}

	private void markStorage(Minecraft mc, List<BlockPos> storage, List<Mark> marks) {
		for (List<BlockPos> cluster : clusters(storage)) {
			if (cluster.size() < MIN_STORAGE) {
				continue;
			}
			int minX = Integer.MAX_VALUE;
			int minY = Integer.MAX_VALUE;
			int minZ = Integer.MAX_VALUE;
			int maxX = Integer.MIN_VALUE;
			int maxY = Integer.MIN_VALUE;
			int maxZ = Integer.MIN_VALUE;
			long sumX = 0;
			long sumY = 0;
			long sumZ = 0;
			for (int i = 0; i < cluster.size(); i++) {
				BlockPos pos = cluster.get(i);
				minX = Math.min(minX, pos.getX());
				minY = Math.min(minY, pos.getY());
				minZ = Math.min(minZ, pos.getZ());
				maxX = Math.max(maxX, pos.getX());
				maxY = Math.max(maxY, pos.getY());
				maxZ = Math.max(maxZ, pos.getZ());
				sumX += pos.getX();
				sumY += pos.getY();
				sumZ += pos.getZ();
			}
			int cx = (int) (sumX / cluster.size());
			int cy = (int) (sumY / cluster.size());
			int cz = (int) (sumZ / cluster.size());
			marks.add(new Mark(new AABB(minX, minY, minZ, maxX + 1.0, maxY + 1.0, maxZ + 1.0), STORAGE_COLOR, null));
			notifyBlock(mc, BlockPos.asLong(cx, cy, cz),
					"[ZeroShift] Storage at " + cx + " " + cy + " " + cz + " (" + cluster.size() + " blocks)");
		}
	}

	private void markSigns(Minecraft mc, List<SignBlockEntity> signs, List<Mark> marks) {
		for (int i = 0; i < signs.size(); i++) {
			SignBlockEntity sign = signs.get(i);
			BlockPos pos = sign.getBlockPos();
			marks.add(new Mark(new AABB(pos), SIGN_COLOR, null));
			String text = signText(sign);
			String message = text.isEmpty()
					? "[ZeroShift] Sign at " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
					: "[ZeroShift] Sign at " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + ": " + text;
			notifyBlock(mc, pos.asLong(), message);
		}
	}

	private void markItems(Minecraft mc, List<Mark> marks) {
		Set<Integer> live = new HashSet<>();
		Vec3 playerPos = mc.player.position();
		double rangeSqr = ITEM_RANGE * (double) ITEM_RANGE;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof ItemEntity item) || !item.isAlive()) {
				continue;
			}
			Vec3 pos = item.position();
			if (pos.distanceToSqr(playerPos) > rangeSqr) {
				continue;
			}
			int id = item.getId();
			live.add(id);
			Vec3 previous = previousItems.get(id);
			previousItems.put(id, pos);
			Vec3 heading = heading(item, previous);
			if (heading == null && isMobDrop(item)) {
				continue;
			}
			Vec3 lineTo = null;
			String message = "[ZeroShift] Dropped " + itemName(item) + " at " + blockText(pos);
			if (heading != null) {
				lineTo = new Vec3(pos.x + heading.x * POINTER_RANGE, pos.y, pos.z + heading.z * POINTER_RANGE);
				message += ", points toward " + Mth.floor(lineTo.x) + " " + Mth.floor(lineTo.y) + " " + Mth.floor(lineTo.z);
				String near = playerAlong(mc, pos, lineTo);
				if (!near.isEmpty()) {
					message += " near " + near;
				}
			}
			marks.add(new Mark(new AABB(pos.x - 0.25, pos.y, pos.z - 0.25, pos.x + 0.25, pos.y + 0.5, pos.z + 0.25), ITEM_COLOR, lineTo));
			notifyItem(mc, id, message);
		}
		announcedItems.retainAll(live);
		previousItems.keySet().retainAll(live);
	}

	private static Vec3 heading(ItemEntity item, Vec3 previous) {
		if (item.getAge() <= 20) {
			return null;
		}
		Vec3 delta = item.getDeltaMovement();
		double stepX = previous == null ? 0.0 : item.getX() - previous.x;
		double stepZ = previous == null ? 0.0 : item.getZ() - previous.z;
		boolean stepped = stepX * stepX + stepZ * stepZ >= POINTER_STEP_SQR;
		boolean sliding = delta.horizontalDistanceSqr() >= POINTER_SPEED_SQR;
		if (!stepped && !sliding) {
			return null;
		}
		double dx = stepped ? stepX : delta.x;
		double dz = stepped ? stepZ : delta.z;
		double length = Math.sqrt(dx * dx + dz * dz);
		if (length < 1.0e-4) {
			return null;
		}
		return new Vec3(dx / length, 0.0, dz / length);
	}

	private static boolean isMobDrop(ItemEntity item) {
		Identifier id = BuiltInRegistries.ITEM.getKey(item.getItem().getItem());
		return id != null && MOB_DROPS.contains(id.getPath());
	}

	private static String itemName(ItemEntity item) {
		String name = item.getItem().getItemName().getString().trim();
		if (name.isEmpty()) {
			return "item";
		}
		return name.length() > 32 ? name.substring(0, 32) : name;
	}

	private static String playerAlong(Minecraft mc, Vec3 from, Vec3 to) {
		Player best = null;
		double bestDist = 12.0 * 12.0;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof Player player) || player == mc.player) {
				continue;
			}
			double dist = distanceToSegmentSqr(player.position(), from, to);
			if (dist < bestDist) {
				bestDist = dist;
				best = player;
			}
		}
		return best == null ? "" : best.getName().getString();
	}

	private static double distanceToSegmentSqr(Vec3 point, Vec3 from, Vec3 to) {
		double ax = to.x - from.x;
		double az = to.z - from.z;
		double lengthSqr = ax * ax + az * az;
		double t = lengthSqr < 1.0e-6 ? 0.0 : ((point.x - from.x) * ax + (point.z - from.z) * az) / lengthSqr;
		t = Mth.clamp(t, 0.0, 1.0);
		double dx = point.x - (from.x + ax * t);
		double dz = point.z - (from.z + az * t);
		return dx * dx + dz * dz;
	}

	private static String signText(SignBlockEntity sign) {
		String front = firstLine(sign.getFrontText());
		if (!front.isEmpty()) {
			return front;
		}
		return firstLine(sign.getBackText());
	}

	private static String firstLine(SignText text) {
		for (int i = 0; i < SignText.LINES; i++) {
			String line = text.getMessage(i, false).getString().trim();
			if (!line.isEmpty()) {
				return line.length() > 32 ? line.substring(0, 32) : line;
			}
		}
		return "";
	}

	private static List<List<BlockPos>> clusters(List<BlockPos> points) {
		int count = points.size();
		int[] parent = new int[count];
		for (int i = 0; i < count; i++) {
			parent[i] = i;
		}
		for (int i = 0; i < count; i++) {
			BlockPos a = points.get(i);
			for (int j = i + 1; j < count; j++) {
				if (chebyshev(a, points.get(j)) <= CLUSTER_RANGE) {
					union(parent, i, j);
				}
			}
		}
		Map<Integer, List<BlockPos>> groups = new HashMap<>();
		for (int i = 0; i < count; i++) {
			groups.computeIfAbsent(find(parent, i), ignored -> new ArrayList<>()).add(points.get(i));
		}
		return new ArrayList<>(groups.values());
	}

	private static int chebyshev(BlockPos a, BlockPos b) {
		return Math.max(Math.abs(a.getX() - b.getX()), Math.max(Math.abs(a.getY() - b.getY()), Math.abs(a.getZ() - b.getZ())));
	}

	private static int find(int[] parent, int index) {
		int root = index;
		while (parent[root] != root) {
			root = parent[root];
		}
		while (parent[index] != root) {
			int next = parent[index];
			parent[index] = root;
			index = next;
		}
		return root;
	}

	private static void union(int[] parent, int a, int b) {
		int ra = find(parent, a);
		int rb = find(parent, b);
		if (ra != rb) {
			parent[rb] = ra;
		}
	}

	private void notifyBlock(Minecraft mc, long key, String message) {
		if (!announcedBlocks.add(key)) {
			return;
		}
		if (!send(mc, message)) {
			announcedBlocks.remove(key);
		}
	}

	private void notifyItem(Minecraft mc, int id, String message) {
		if (!announcedItems.add(id)) {
			return;
		}
		if (!send(mc, message)) {
			announcedItems.remove(id);
		}
	}

	private boolean send(Minecraft mc, String message) {
		if (messagesThisScan >= CHAT_BUDGET || mc.player == null) {
			return false;
		}
		messagesThisScan++;
		mc.player.sendSystemMessage(Component.literal(message));
		return true;
	}

	private static String blockText(Vec3 pos) {
		return Mth.floor(pos.x) + " " + Mth.floor(pos.y) + " " + Mth.floor(pos.z);
	}

	private static void draw(List<Mark> marks) {
		for (int i = 0; i < marks.size(); i++) {
			Mark mark = marks.get(i);
			Gizmos.cuboid(mark.box, GizmoStyle.stroke(mark.color, LINE_WIDTH)).setAlwaysOnTop();
			if (mark.lineTo != null) {
				Gizmos.line(mark.box.getCenter(), mark.lineTo, mark.color).setAlwaysOnTop();
			}
		}
	}

	private record Mark(AABB box, int color, Vec3 lineTo) {
	}
}
