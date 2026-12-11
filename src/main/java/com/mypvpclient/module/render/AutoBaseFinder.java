package com.mypvpclient.module.render;

import com.mypvpclient.config.ClientEdition;
import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.util.ArmSwing;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.WitherRoseBlock;
import net.minecraft.world.level.block.state.BlockState;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Reads chunks the client already has. Walking uses ordinary keys and stops short.
 * Digging uses the normal break timer on dirt, stone, and deepslate only.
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
	private static final int TRAP_COLOR = 0xFFFF4455;
	private static final float LINE_WIDTH = 2.0f;
	private static final double STAND_OFF = 2.0;
	private static final Set<String> GROUND = Set.of(
			"dirt", "coarse_dirt", "rooted_dirt", "dirt_path", "farmland", "grass_block", "podzol", "mycelium",
			"mud", "packed_mud", "clay", "gravel", "sand", "red_sand", "sandstone", "red_sandstone",
			"stone", "deepslate", "tuff", "andesite", "diorite", "granite", "calcite", "dripstone_block",
			"moss_block", "snow_block");
	private static final Set<String> MOB_DROPS = Set.of(
			"rotten_flesh", "bone", "arrow", "string", "spider_eye", "gunpowder", "gold_nugget",
			"leather", "feather", "chicken", "beef", "porkchop", "mutton", "cod", "salmon",
			"pufferfish", "tropical_fish", "slime_ball", "ink_sac", "glow_ink_sac", "stick", "bowl",
			"wheat_seeds", "beetroot_seeds", "melon_seeds", "pumpkin_seeds", "phantom_membrane");

	private final Set<Long> announcedBlocks = new HashSet<>();
	private final Set<Integer> announcedItems = new HashSet<>();
	private final Map<Integer, Vec3> previousItems = new HashMap<>();
	private volatile List<Mark> visible = List.of();
	private final Random rng = new Random();
	private static AutoBaseFinder instance;
	private ClientLevel lastLevel;
	private boolean hooked;
	private int ticks;
	private int messagesThisScan;
	private int burstLeft;
	private int releaseLeft;
	private int pauseLeft;
	private int strafeLeft;
	private int strafeSign;
	private int jumpCooldown;
	private int stuckTicks;
	private float lookWander;
	private boolean holdForward;
	private boolean holdLeft;
	private boolean holdRight;
	private boolean holdJump;
	private boolean holdSprint;
	private BlockPos miningPos;
	private int minePause;
	private final List<BlockPos> containers = new ArrayList<>();
	private final Set<Long> searched = new HashSet<>();
	private final BooleanSetting diamonds = new BooleanSetting("Diamonds", this, true);
	private final BooleanSetting netherite = new BooleanSetting("Netherite", this, true);
	private final BooleanSetting emeralds = new BooleanSetting("Emeralds", this, false);
	private final BooleanSetting gold = new BooleanSetting("Gold", this, false);
	private final BooleanSetting iron = new BooleanSetting("Iron", this, false);
	private final BooleanSetting elytra = new BooleanSetting("Elytra", this, true);
	private final BooleanSetting totems = new BooleanSetting("Totems", this, true);
	private final BooleanSetting gapples = new BooleanSetting("Golden Apples", this, true);
	private final BooleanSetting pearls = new BooleanSetting("Pearls", this, true);
	private final BooleanSetting shulkers = new BooleanSetting("Shulkers", this, true);
	private final BooleanSetting spawners = new BooleanSetting("Spawners", this, true);
	private final BooleanSetting books = new BooleanSetting("Enchanted Books", this, true);
	private BlockPos opening;
	private int openWait;
	private int openTries;
	private int lootWait;
	private boolean wantLoot;

	public AutoBaseFinder() {
		super("AutoBaseFinder", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN, ClientEdition.active() == ClientEdition.DONUT);
		setDescription("Walks to chests, barrels, and shulkers, then takes only the toggled items. It does not break the container or dig traps.");
		addSetting(diamonds);
		addSetting(netherite);
		addSetting(emeralds);
		addSetting(gold);
		addSetting(iron);
		addSetting(elytra);
		addSetting(totems);
		addSetting(gapples);
		addSetting(pearls);
		addSetting(shulkers);
		addSetting(spawners);
		addSetting(books);
		instance = this;
	}

	public static Input steer() {
		AutoBaseFinder module = instance;
		Minecraft mc = Minecraft.getInstance();
		if (module == null || !module.isEnabled() || mc.player == null || mc.gui.screen() != null) {
			return null;
		}
		if (mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()) {
			return null;
		}
		if (!module.holdForward && !module.holdLeft && !module.holdRight && !module.holdJump) {
			return null;
		}
		return new Input(module.holdForward, false, module.holdLeft, module.holdRight, module.holdJump, false, module.holdSprint);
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
		clearHold();
		Minecraft mc = Minecraft.getInstance();
		stopMine(mc);
		finishSearch(mc, false);
	}

	@Override
	public void onPreTick() {
		Minecraft mc = Minecraft.getInstance();
		if (lootTick(mc)) {
			clearHold();
			return;
		}
		updateWalk(mc);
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
			containers.clear();
			searched.clear();
			visible = List.of();
			clearHold();
			finishSearch(mc, false);
		}
		messagesThisScan = 0;
		List<Mark> marks = new ArrayList<>();
		List<BlockPos> storage = new ArrayList<>();
		List<BlockPos> foundContainers = new ArrayList<>();
		List<SignBlockEntity> signs = new ArrayList<>();
		collectBlocks(mc, storage, foundContainers, signs);
		containers.clear();
		containers.addAll(foundContainers);
		markStorage(mc, storage, marks);
		markSigns(mc, signs, marks);
		markItems(mc, marks);
		visible = List.copyOf(marks);
	}

	private void collectBlocks(Minecraft mc, List<BlockPos> storage, List<BlockPos> foundContainers, List<SignBlockEntity> signs) {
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
						BlockPos pos = blockEntity.getBlockPos().immutable();
						storage.add(pos);
						if (isSearchable(blockEntity) && !mc.level.getBlockState(pos).is(Blocks.TRAPPED_CHEST) && !trapVolume(mc, pos)) {
							foundContainers.add(pos);
						}
					}
				}
			}
		}
	}

	private static boolean isSearchable(BlockEntity blockEntity) {
		return blockEntity instanceof ChestBlockEntity
				|| blockEntity instanceof BarrelBlockEntity
				|| blockEntity instanceof ShulkerBoxBlockEntity;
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
			BlockPos center = new BlockPos(cx, cy, cz);
			boolean trap = trapVolume(mc, center);
			String message = trap
					? "[ZeroShift] Trap at " + cx + " " + cy + " " + cz + ". Staying clear, not mining."
					: "[ZeroShift] Storage at " + cx + " " + cy + " " + cz + " (" + cluster.size() + " blocks)";
			marks.add(new Mark(new AABB(minX, minY, minZ, maxX + 1.0, maxY + 1.0, maxZ + 1.0), trap ? TRAP_COLOR : STORAGE_COLOR, null, trap));
			notifyBlock(mc, BlockPos.asLong(cx, cy, cz), message);
		}
	}

	private void markSigns(Minecraft mc, List<SignBlockEntity> signs, List<Mark> marks) {
		for (int i = 0; i < signs.size(); i++) {
			SignBlockEntity sign = signs.get(i);
			BlockPos pos = sign.getBlockPos();
			boolean trap = trapVolume(mc, pos);
			marks.add(new Mark(new AABB(pos), trap ? TRAP_COLOR : SIGN_COLOR, null, trap));
			String text = signText(sign);
			String message = "[ZeroShift] Sign at " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
			if (!text.isEmpty()) {
				message += ": " + text;
			}
			if (trap) {
				message += ". Trap, staying clear.";
			}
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
			BlockPos itemPos = BlockPos.containing(pos);
			boolean trap = trapVolume(mc, itemPos);
			if (trap) {
				message += ". Trap, staying clear.";
			}
			marks.add(new Mark(new AABB(pos.x - 0.25, pos.y, pos.z - 0.25, pos.x + 0.25, pos.y + 0.5, pos.z + 0.25),
					trap ? TRAP_COLOR : ITEM_COLOR, lineTo, trap));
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

	private void updateWalk(Minecraft mc) {
		boolean trying = holdForward;
		clearHold();
		if (!isEnabled() || mc.player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
			stopMine(mc);
			return;
		}
		if (mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()
				|| mc.options.keyAttack.isDown()) {
			miningPos = null;
			return;
		}
		Vec3 aim = pickApproach(mc);
		if (aim == null) {
			stuckTicks = 0;
			stopMine(mc);
			return;
		}
		BlockPos way = blockInWay(mc, aim);
		if (way != null) {
			BlockState state = mc.level.getBlockState(way);
			if (canDig(mc, way, state)) {
				stuckTicks = 0;
				holdForward = false;
				holdSprint = false;
				easeLook(mc, Vec3.atCenterOf(way));
				if (!facing(mc, way)) {
					return;
				}
				if (minePause > 0) {
					minePause--;
					return;
				}
				if (miningPos != null && !miningPos.equals(way)) {
					stopMine(mc);
				}
				miningPos = way;
				mc.gameMode.continueDestroyBlock(way, faceTowardPlayer(mc, way));
				if ((ticks & 3) == 0) {
					ArmSwing.swing(mc.player, InteractionHand.MAIN_HAND);
				}
				if (mc.level.getBlockState(way).isAir()) {
					stopMine(mc);
					minePause = 3 + rng.nextInt(5);
				}
				return;
			}
			stopMine(mc);
			if (strafeSign == 0) {
				strafeSign = rng.nextBoolean() ? -1 : 1;
			}
			holdLeft = strafeSign < 0;
			holdRight = strafeSign > 0;
			String note = isTrap(state) || mc.level.getBlockEntity(way) != null || touchesFind(way)
					? "[ZeroShift] Leaving that block. Not digging a trap or a base."
					: "[ZeroShift] Leaving that block. Only digging dirt, stone, and deepslate.";
			sayOnce(mc, way.asLong() ^ 0x5A17_0000_0000_0000L, note);
			return;
		} else {
			stopMine(mc);
		}
		easeLook(mc, aim);
		if (jumpCooldown > 0) {
			jumpCooldown--;
		}
		Vec3 motion = mc.player.position().subtract(mc.player.xo, mc.player.yo, mc.player.zo);
		if (trying && motion.horizontalDistanceSqr() < 0.0008) {
			stuckTicks++;
		} else if (motion.horizontalDistanceSqr() >= 0.0008) {
			stuckTicks = 0;
		}
		if (hazardAhead(mc)) {
			if (strafeSign == 0) {
				strafeSign = rng.nextBoolean() ? -1 : 1;
			}
			holdForward = false;
			holdSprint = false;
			holdLeft = strafeSign < 0;
			holdRight = strafeSign > 0;
			if (stuckTicks == 20) {
				sayOnce(mc, mc.player.blockPosition().asLong() ^ 0x5A17_0000_0000_0000L, "[ZeroShift] Trap in the way. Going around it.");
			}
			return;
		}
		if (stuckTicks > 35) {
			stuckTicks = 0;
			pauseLeft = 18 + rng.nextInt(20);
			strafeSign = -strafeSign;
			sayOnce(mc, mc.player.blockPosition().asLong() ^ 0x11AA_0000_0000_0000L, "[ZeroShift] Path is blocked. Not digging that block.");
		}
		if (pauseLeft > 0) {
			pauseLeft--;
			return;
		}
		if (releaseLeft > 0) {
			releaseLeft--;
			return;
		}
		if (burstLeft <= 0) {
			if (rng.nextInt(16) == 0) {
				pauseLeft = 10 + rng.nextInt(26);
				return;
			}
			burstLeft = 12 + rng.nextInt(26);
			holdSprint = rng.nextFloat() < 0.3f;
		}
		burstLeft--;
		holdForward = true;
		if (burstLeft == 0) {
			releaseLeft = 2 + rng.nextInt(5);
			holdSprint = false;
		}
		if (strafeLeft > 0) {
			strafeLeft--;
			holdLeft = strafeSign < 0;
			holdRight = strafeSign > 0;
		} else if (rng.nextInt(45) == 0) {
			strafeLeft = 3 + rng.nextInt(7);
			strafeSign = rng.nextBoolean() ? -1 : 1;
		}
		if (mc.player.onGround() && mc.player.horizontalCollision && jumpCooldown == 0 && stepIsClear(mc)) {
			holdJump = true;
			jumpCooldown = 14 + rng.nextInt(12);
		}
	}

	private Vec3 pickApproach(Minecraft mc) {
		Vec3 player = mc.player.position();
		Vec3 containerAim = aimAtContainer(player);
		if (containerAim != null) {
			return containerAim;
		}
		Vec3 best = null;
		double bestDist = Double.MAX_VALUE;
		List<Mark> marks = visible;
		for (int i = 0; i < marks.size(); i++) {
			Mark mark = marks.get(i);
			if (mark.trap) {
				continue;
			}
			Vec3 center = mark.box.getCenter();
			double dx = center.x - player.x;
			double dz = center.z - player.z;
			double dist = Math.sqrt(dx * dx + dz * dz);
			if (dist < STAND_OFF + 0.5 || dist > 96.0 || dist >= bestDist) {
				continue;
			}
			bestDist = dist;
			double scale = (dist - STAND_OFF) / dist;
			best = new Vec3(player.x + dx * scale, center.y + 0.5, player.z + dz * scale);
		}
		return best;
	}

	private Vec3 aimAtContainer(Vec3 player) {
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (int i = 0; i < containers.size(); i++) {
			BlockPos pos = containers.get(i);
			if (searched.contains(pos.asLong())) {
				continue;
			}
			double dx = pos.getX() + 0.5 - player.x;
			double dz = pos.getZ() + 0.5 - player.z;
			double dist = Math.sqrt(dx * dx + dz * dz);
			if (dist < STAND_OFF + 0.4 || dist > 96.0 || dist >= bestDist) {
				continue;
			}
			bestDist = dist;
			best = pos;
		}
		if (best == null) {
			return null;
		}
		double dx = best.getX() + 0.5 - player.x;
		double dz = best.getZ() + 0.5 - player.z;
		double dist = Math.sqrt(dx * dx + dz * dz);
		double scale = (dist - STAND_OFF) / dist;
		return new Vec3(player.x + dx * scale, best.getY() + 0.5, player.z + dz * scale);
	}

	private boolean lootTick(Minecraft mc) {
		if (!isEnabled() || mc.player == null || mc.level == null || mc.gameMode == null) {
			return false;
		}
		if (wantLoot && mc.gui.screen() != null && storageSlots(mc.gui.screen()) <= 0) {
			finishSearch(mc, true);
			return true;
		}
		if (wantLoot && mc.gui.screen() instanceof AbstractContainerScreen<?> screen && storageSlots(screen) > 0) {
			lootScreen(mc, screen);
			return true;
		}
		if (mc.gui.screen() != null || mc.options.keyUse.isDown()) {
			return false;
		}
		if (opening != null) {
			if (--openWait <= 0) {
				openTries++;
				BlockPos failed = opening;
				opening = null;
				wantLoot = false;
				if (openTries >= 2) {
					searched.add(failed.asLong());
					openTries = 0;
				}
			}
			return true;
		}
		if (miningPos != null) {
			return false;
		}
		BlockPos chest = nearestContainer(mc);
		if (chest == null) {
			return false;
		}
		easeLook(mc, Vec3.atCenterOf(chest));
		if (!facing(mc, chest)) {
			return true;
		}
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(chest), faceTowardPlayer(mc, chest), chest, false);
		mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
		ArmSwing.swing(mc.player, InteractionHand.MAIN_HAND);
		opening = chest;
		wantLoot = true;
		openWait = 16;
		lootWait = 8;
		return true;
	}

	private void lootScreen(Minecraft mc, AbstractContainerScreen<?> screen) {
		openTries = 0;
		AbstractContainerMenu menu = screen.getMenu();
		int chestSlots = storageSlots(screen);
		if (chestSlots <= 0) {
			finishSearch(mc, true);
			return;
		}
		if (lootWait > 0) {
			lootWait--;
			return;
		}
		if (!mc.player.containerMenu.getCarried().isEmpty()) {
			return;
		}
		for (int index = 0; index < chestSlots && index < menu.slots.size(); index++) {
			Slot slot = menu.getSlot(index);
			if (!slot.hasItem() || !wanted(slot.getItem())) {
				continue;
			}
			if (!canHold(mc, slot.getItem())) {
				sayOnce(mc, 0x1CE_0000_0000_0000L, "[ZeroShift] Inventory full. Left the rest in the chest.");
				finishSearch(mc, true);
				return;
			}
			mc.gameMode.handleContainerInput(menu.containerId, index, 0, ContainerInput.QUICK_MOVE, mc.player);
			lootWait = 4 + rng.nextInt(4);
			return;
		}
		finishSearch(mc, true);
	}

	/** Chest and barrel menus expose a row count. A shulker menu does not; vanilla shulkers are 27 slots. */
	private static int storageSlots(Screen screen) {
		if (!(screen instanceof AbstractContainerScreen<?> container)) {
			return 0;
		}
		AbstractContainerMenu menu = container.getMenu();
		if (menu instanceof ChestMenu chest) {
			return chest.getRowCount() * 9;
		}
		if (menu instanceof ShulkerBoxMenu) {
			return 27;
		}
		return 0;
	}

	private BlockPos nearestContainer(Minecraft mc) {
		Vec3 player = mc.player.position();
		BlockPos best = null;
		double bestDist = 4.2 * 4.2;
		for (int i = 0; i < containers.size(); i++) {
			BlockPos pos = containers.get(i);
			if (searched.contains(pos.asLong())) {
				continue;
			}
			double dist = player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
			if (dist < bestDist) {
				bestDist = dist;
				best = pos;
			}
		}
		return best;
	}

	private boolean wanted(ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (id == null) {
			return false;
		}
		String path = id.getPath();
		if (gapples.isEnabled() && (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE))) {
			return true;
		}
		if (diamonds.isEnabled() && path.contains("diamond")) {
			return true;
		}
		if (netherite.isEnabled() && (path.contains("netherite") || path.equals("ancient_debris"))) {
			return true;
		}
		if (emeralds.isEnabled() && (path.equals("emerald") || path.equals("emerald_block"))) {
			return true;
		}
		if (gold.isEnabled() && (path.equals("gold_ingot") || path.equals("gold_block") || path.equals("gold_nugget") || path.equals("raw_gold"))) {
			return true;
		}
		if (iron.isEnabled() && (path.equals("iron_ingot") || path.equals("iron_block") || path.equals("iron_nugget") || path.equals("raw_iron"))) {
			return true;
		}
		if (elytra.isEnabled() && stack.is(Items.ELYTRA)) {
			return true;
		}
		if (totems.isEnabled() && stack.is(Items.TOTEM_OF_UNDYING)) {
			return true;
		}
		if (pearls.isEnabled() && stack.is(Items.ENDER_PEARL)) {
			return true;
		}
		if (shulkers.isEnabled() && path.endsWith("shulker_box")) {
			return true;
		}
		if (spawners.isEnabled() && path.contains("spawner")) {
			return true;
		}
		return books.isEnabled() && stack.is(Items.ENCHANTED_BOOK);
	}

	private static boolean canHold(Minecraft mc, ItemStack stack) {
		Inventory inventory = mc.player.getInventory();
		for (int slot = 0; slot < 36; slot++) {
			ItemStack held = inventory.getItem(slot);
			if (held.isEmpty()) {
				return true;
			}
			if (held.getItem() == stack.getItem() && held.getCount() < held.getMaxStackSize()) {
				return true;
			}
		}
		return false;
	}

	private void finishSearch(Minecraft mc, boolean remember) {
		if (remember && mc.level != null) {
			BlockPos pos = opening;
			if (pos == null && storageSlots(mc.gui.screen()) > 0) {
				pos = mc.player == null ? null : nearestContainer(mc);
			}
			if (pos != null) {
				searched.add(pos.asLong());
				for (Direction direction : Direction.Plane.HORIZONTAL) {
					BlockPos side = pos.relative(direction);
					BlockEntity neighbor = mc.level.getBlockEntity(side);
					if (neighbor instanceof ChestBlockEntity) {
						searched.add(side.asLong());
					}
				}
			}
		}
		if (wantLoot && mc.player != null && mc.gui.screen() != null) {
			mc.player.closeContainer();
		}
		opening = null;
		wantLoot = false;
		openWait = 0;
		lootWait = 0;
	}

	private void easeLook(Minecraft mc, Vec3 aim) {
		double dx = aim.x - mc.player.getX();
		double dz = aim.z - mc.player.getZ();
		float desiredYaw = (float) Math.toDegrees(Mth.atan2(-dx, dz));
		float diff = Mth.wrapDegrees(desiredYaw - mc.player.getYRot());
		float limit = Math.abs(diff) < 10.0f ? 1.15f : 2.1f + rng.nextFloat() * 1.6f;
		float step = Mth.clamp(diff, -limit, limit);
		step += (rng.nextFloat() - 0.5f) * 0.22f;
		mc.player.setYRot(mc.player.getYRot() + step);
		if ((ticks & 7) == 0) {
			lookWander = Mth.clamp(lookWander + (rng.nextFloat() - 0.5f) * 0.9f, -5.0f, 7.0f);
		}
		double dy = aim.y - mc.player.getEyeY();
		double horiz = Math.max(0.25, Math.sqrt(dx * dx + dz * dz));
		float desiredPitch = (float) Math.toDegrees(-Mth.atan2(dy, horiz));
		desiredPitch = Mth.clamp(desiredPitch + lookWander * 0.25f, -70.0f, 40.0f);
		float pitchDiff = desiredPitch - mc.player.getXRot();
		float pitchLimit = Math.abs(pitchDiff) > 18.0f ? 1.8f : 0.7f;
		mc.player.setXRot(mc.player.getXRot() + Mth.clamp(pitchDiff, -pitchLimit, pitchLimit));
	}

	private BlockPos blockInWay(Minecraft mc, Vec3 aim) {
		if (miningPos != null && !mc.level.getBlockState(miningPos).isAir()) {
			return miningPos;
		}
		BlockPos forward = ahead(mc, 0.8);
		boolean feetBlocked = solidBlock(mc, forward);
		boolean headBlocked = solidBlock(mc, forward.above());
		BlockPos feet = mc.player.blockPosition();
		double dy = aim.y - mc.player.getY();
		if (dy < -1.5 && !feetBlocked && solidBlock(mc, forward.below())) {
			return forward.below();
		}
		if (feetBlocked && headBlocked) {
			return forward;
		}
		if (headBlocked && !feetBlocked) {
			return forward.above();
		}
		if (dy > 2.0 && solidBlock(mc, feet.above(2))) {
			return feet.above(2);
		}
		return null;
	}

	private static boolean solidBlock(Minecraft mc, BlockPos pos) {
		BlockState state = mc.level.getBlockState(pos);
		return !state.isAir() && state.isSolid();
	}

	private boolean canDig(Minecraft mc, BlockPos pos, BlockState state) {
		if (state.isAir() || !state.isSolid() || isTrap(state)) {
			return false;
		}
		if (mc.level.getBlockEntity(pos) != null || touchesFind(pos)) {
			return false;
		}
		if (state.getDestroyProgress(mc.player, mc.level, pos) <= 0.0f) {
			return false;
		}
		if (mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 4.5 * 4.5) {
			return false;
		}
		if (pos.getY() <= mc.player.getBlockY()) {
			BlockState under = mc.level.getBlockState(pos.below());
			if (isTrap(under) || under.getFluidState().is(FluidTags.LAVA) || pit(mc, pos)) {
				return false;
			}
		}
		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		if (id == null || !id.getNamespace().equals("minecraft")) {
			return false;
		}
		String path = id.getPath();
		return GROUND.contains(path) || path.endsWith("_ore") || path.endsWith("_leaves");
	}

	private boolean touchesFind(BlockPos pos) {
		Vec3 center = Vec3.atCenterOf(pos);
		List<Mark> marks = visible;
		for (int i = 0; i < marks.size(); i++) {
			if (marks.get(i).box.inflate(1.0).contains(center)) {
				return true;
			}
		}
		return false;
	}

	private static boolean facing(Minecraft mc, BlockPos pos) {
		Vec3 eye = mc.player.getEyePosition();
		Vec3 toward = Vec3.atCenterOf(pos).subtract(eye);
		float desiredYaw = (float) Math.toDegrees(Mth.atan2(-toward.x, toward.z));
		return Math.abs(Mth.wrapDegrees(desiredYaw - mc.player.getYRot())) < 28.0f;
	}

	private static Direction faceTowardPlayer(Minecraft mc, BlockPos pos) {
		double dx = mc.player.getX() - (pos.getX() + 0.5);
		double dy = mc.player.getEyeY() - (pos.getY() + 0.5);
		double dz = mc.player.getZ() - (pos.getZ() + 0.5);
		double ax = Math.abs(dx);
		double ay = Math.abs(dy);
		double az = Math.abs(dz);
		if (ay >= ax && ay >= az) {
			return dy > 0.0 ? Direction.UP : Direction.DOWN;
		}
		if (ax >= az) {
			return dx > 0.0 ? Direction.EAST : Direction.WEST;
		}
		return dz > 0.0 ? Direction.SOUTH : Direction.NORTH;
	}

	private void stopMine(Minecraft mc) {
		if (miningPos != null && mc.gameMode != null) {
			mc.gameMode.stopDestroyBlock();
		}
		miningPos = null;
	}

	private boolean hazardAhead(Minecraft mc) {
		BlockPos ahead = ahead(mc, 0.9);
		return isTrap(mc.level.getBlockState(ahead))
				|| isTrap(mc.level.getBlockState(ahead.below()))
				|| pit(mc, ahead);
	}

	private boolean stepIsClear(Minecraft mc) {
		BlockPos ahead = ahead(mc, 0.7);
		BlockState feet = mc.level.getBlockState(ahead);
		BlockState head = mc.level.getBlockState(ahead.above());
		BlockState aboveHead = mc.level.getBlockState(ahead.above(2));
		return feet.isSolid() && !head.isSolid() && !aboveHead.isSolid() && !isTrap(feet) && !isTrap(mc.level.getBlockState(ahead.below()));
	}

	private static BlockPos ahead(Minecraft mc, double distance) {
		float yaw = mc.player.getYRot() * ((float) Math.PI / 180.0f);
		double x = mc.player.getX() - Mth.sin(yaw) * distance;
		double z = mc.player.getZ() + Mth.cos(yaw) * distance;
		return BlockPos.containing(x, mc.player.getY(), z);
	}

	private static boolean pit(Minecraft mc, BlockPos aheadFeet) {
		BlockPos cursor = aheadFeet.below();
		for (int i = 0; i < 3; i++) {
			BlockState state = mc.level.getBlockState(cursor);
			if (isTrap(state) || state.getFluidState().is(FluidTags.LAVA)) {
				return true;
			}
			if (state.isSolid() || state.getFluidState().is(FluidTags.WATER)) {
				return false;
			}
			cursor = cursor.below();
		}
		return true;
	}

	private static boolean trapVolume(Minecraft mc, BlockPos center) {
		int nasty = 0;
		int obsidian = 0;
		for (Direction direction : Direction.values()) {
			BlockState neighbor = mc.level.getBlockState(center.relative(direction));
			if (neighbor.is(Blocks.OBSIDIAN) || neighbor.is(Blocks.CRYING_OBSIDIAN)) {
				obsidian++;
			}
		}
		if (obsidian >= 4) {
			return true;
		}
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int dy = -2; dy <= 2; dy++) {
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
					BlockState state = mc.level.getBlockState(cursor);
					if (isTrap(state)) {
						nasty++;
					}
				}
			}
		}
		BlockState feet = mc.level.getBlockState(center);
		BlockState above = mc.level.getBlockState(center.above());
		if (feet.getBlock() instanceof SoulSandBlock && above.getFluidState().is(FluidTags.WATER)) {
			return true;
		}
		return nasty >= 2;
	}

	private static boolean isTrap(BlockState state) {
		var block = state.getBlock();
		if (block instanceof PowderSnowBlock
				|| block instanceof PointedDripstoneBlock
				|| block instanceof TntBlock
				|| block instanceof TripWireBlock
				|| block instanceof TripWireHookBlock
				|| block instanceof BasePressurePlateBlock
				|| block instanceof MagmaBlock
				|| block instanceof WitherRoseBlock
				|| block instanceof SweetBerryBushBlock
				|| block instanceof CactusBlock
				|| block instanceof FireBlock
				|| block instanceof WebBlock) {
			return true;
		}
		return state.getFluidState().is(FluidTags.LAVA);
	}

	private void sayOnce(Minecraft mc, long key, String message) {
		if (mc.player != null && announcedBlocks.add(key)) {
			mc.player.sendSystemMessage(Component.literal(message));
		}
	}

	private void clearHold() {
		holdForward = false;
		holdLeft = false;
		holdRight = false;
		holdJump = false;
		holdSprint = false;
	}

	private record Mark(AABB box, int color, Vec3 lineTo, boolean trap) {
	}
}
