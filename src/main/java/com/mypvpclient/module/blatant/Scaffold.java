package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.ArmSwing;
import com.mypvpclient.util.RotationManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class Scaffold extends Module {
	private static final Direction[] SUPPORT_ORDER = {
			Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP
	};

	private final BooleanSetting silentRotations = new BooleanSetting("Silent Rotations", this, true);
	private final BooleanSetting moveFix = new BooleanSetting("MoveFix", this, true);
	private final BooleanSetting keepY = new BooleanSetting("Keep Y", this, true);
	private final BooleanSetting fastTower = new BooleanSetting("Fast Tower", this, true);
	private final NumberSetting extend = new NumberSetting("Extend", this, 0.0, 0.0, 3.0, 0.5);

	private final Set<BlockPos> placedThisTick = new HashSet<>();
	private boolean yLocked;
	private int lockedY;

	public Scaffold() {
		super("Scaffold", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Bridges under your feet, holds a flat sprint-jump line, and towers while jump is held.");
		addSetting(silentRotations);
		addSetting(moveFix);
		addSetting(keepY);
		addSetting(fastTower);
		addSetting(extend);
	}

	@Override
	public void onDisable() {
		yLocked = false;
		placedThisTick.clear();
		RotationManager.clearRotation();
	}

	@Override
	public void onPreTick() {
		Minecraft mc = Minecraft.getInstance();
		if (!canRun(mc)) {
			return;
		}
		// Lock Keep-Y before this tick's jump, then aim so MoveFix matches the place look.
		boolean tower = shouldTower(mc);
		int targetY = resolveTargetY(mc.player);
		if (!silentRotations.isEnabled() || !holdBlock(mc)) {
			return;
		}
		List<BlockPos> positions = bridgePositions(mc, targetY, tower);
		for (int i = 0; i < positions.size(); i++) {
			BlockHitResult hit = peekClick(mc, positions.get(i));
			if (hit != null) {
				aim(mc.player, hit.getLocation());
				return;
			}
		}
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		placedThisTick.clear();
		if (!canRun(mc) || !holdBlock(mc)) {
			return;
		}
		boolean tower = shouldTower(mc);
		if (tower) {
			mc.player.setDeltaMovement(0.0, 0.42, 0.0);
		}
		int targetY = resolveTargetY(mc.player);
		List<BlockPos> positions = bridgePositions(mc, targetY, tower);
		for (int i = 0; i < positions.size(); i++) {
			placeAt(mc, positions.get(i));
		}
	}

	private List<BlockPos> bridgePositions(Minecraft mc, int targetY, boolean tower) {
		LocalPlayer player = mc.player;
		List<BlockPos> positions = new ArrayList<>();
		if (tower) {
			positions.add(player.blockPosition().below());
		}
		double[] direction = movementDirection(mc);
		addUnique(positions, BlockPos.containing(player.getX(), targetY, player.getZ()));
		int extra = Mth.floor(extend.getValue() + 1.0E-4);
		for (int step = 1; step <= extra; step++) {
			addUnique(positions, BlockPos.containing(
					player.getX() + direction[0] * step,
					targetY,
					player.getZ() + direction[1] * step));
		}
		return positions;
	}

	/**
	 * Direct face first. If the target is only reachable on a diagonal or past Extend,
	 * place one adjacent support that already has a solid neighbor, then click that support.
	 */
	private BlockHitResult findPlacementAnchor(BlockPos target) {
		Minecraft mc = Minecraft.getInstance();
		BlockHitResult direct = directAnchor(mc, target);
		if (direct != null) {
			return direct;
		}
		for (int i = 0; i < SUPPORT_ORDER.length; i++) {
			Direction towardSupport = SUPPORT_ORDER[i];
			BlockPos intermediate = target.relative(towardSupport);
			if (!isReplaceable(mc, intermediate) || placedThisTick.contains(intermediate) || blocksPlayer(mc.player, intermediate)) {
				continue;
			}
			BlockHitResult support = directAnchor(mc, intermediate);
			if (support == null) {
				continue;
			}
			click(mc, intermediate, support);
			if (!placedThisTick.contains(intermediate)) {
				continue;
			}
			return faceHit(intermediate, towardSupport.getOpposite());
		}
		return null;
	}

	private BlockHitResult peekClick(Minecraft mc, BlockPos target) {
		if (!isReplaceable(mc, target)) {
			return null;
		}
		BlockHitResult direct = directAnchor(mc, target);
		if (direct != null) {
			return direct;
		}
		for (int i = 0; i < SUPPORT_ORDER.length; i++) {
			Direction towardSupport = SUPPORT_ORDER[i];
			BlockPos intermediate = target.relative(towardSupport);
			if (!isReplaceable(mc, intermediate) || blocksPlayer(mc.player, intermediate)) {
				continue;
			}
			BlockHitResult support = directAnchor(mc, intermediate);
			if (support != null) {
				return support;
			}
		}
		return null;
	}

	private BlockHitResult directAnchor(Minecraft mc, BlockPos target) {
		for (int i = 0; i < SUPPORT_ORDER.length; i++) {
			Direction towardSupport = SUPPORT_ORDER[i];
			BlockPos neighbor = target.relative(towardSupport);
			if (!isSupport(mc, neighbor)) {
				continue;
			}
			return faceHit(neighbor, towardSupport.getOpposite());
		}
		return null;
	}

	private static BlockHitResult faceHit(BlockPos neighbor, Direction face) {
		Vec3 hit = Vec3.atCenterOf(neighbor).add(Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(0.5));
		return new BlockHitResult(hit, face, neighbor, false);
	}

	private void placeAt(Minecraft mc, BlockPos target) {
		if (!isReplaceable(mc, target) || placedThisTick.contains(target) || blocksPlayer(mc.player, target)) {
			return;
		}
		BlockHitResult anchor = findPlacementAnchor(target);
		if (anchor == null) {
			return;
		}
		click(mc, target, anchor);
	}

	private void click(Minecraft mc, BlockPos placed, BlockHitResult hit) {
		LocalPlayer player = mc.player;
		if (silentRotations.isEnabled()) {
			aim(player, hit.getLocation());
		}
		InteractionResult result = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
		if (result.consumesAction()) {
			ArmSwing.swing(player, InteractionHand.MAIN_HAND);
			placedThisTick.add(placed);
		}
	}

	private void aim(LocalPlayer player, Vec3 point) {
		Vec3 eyes = player.getEyePosition();
		double dx = point.x - eyes.x;
		double dy = point.y - eyes.y;
		double dz = point.z - eyes.z;
		float yaw = (float) Math.toDegrees(Mth.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		pitch = Mth.clamp(pitch, -90.0f, 90.0f);
		RotationManager.setSilentRotation(yaw, pitch, moveFix.isEnabled());
		if (player.connection != null) {
			player.connection.send(new ServerboundMovePlayerPacket.Rot(
					yaw, pitch, player.onGround(), player.horizontalCollision));
		}
	}

	private int resolveTargetY(LocalPlayer player) {
		int ground = Mth.floor(player.getY()) - 1;
		if (!keepY.isEnabled() || player.isShiftKeyDown() || !hasHorizontalInput(player)) {
			yLocked = false;
			lockedY = ground;
			return ground;
		}
		if (!yLocked) {
			lockedY = ground;
			yLocked = true;
		}
		return lockedY;
	}

	private boolean shouldTower(Minecraft mc) {
		if (!fastTower.isEnabled() || !mc.options.keyJump.isDown()) {
			return false;
		}
		Vec3 velocity = mc.player.getDeltaMovement();
		return Math.hypot(velocity.x, velocity.z) < 0.15;
	}

	private static boolean canRun(Minecraft mc) {
		return mc.player != null && mc.level != null && mc.gameMode != null && mc.gui.screen() == null;
	}

	private static boolean hasHorizontalInput(LocalPlayer player) {
		if (player.input == null) {
			return false;
		}
		Vec2 move = player.input.getMoveVector();
		return move.x != 0.0f || move.y != 0.0f;
	}

	private static boolean holdBlock(Minecraft mc) {
		Inventory inventory = mc.player.getInventory();
		if (isBridgeBlock(inventory.getSelectedItem())) {
			return true;
		}
		for (int slot = 0; slot < 9; slot++) {
			if (isBridgeBlock(inventory.getItem(slot))) {
				inventory.setSelectedSlot(slot);
				return true;
			}
		}
		return false;
	}

	private static boolean isBridgeBlock(ItemStack stack) {
		if (!(stack.getItem() instanceof BlockItem blockItem)) {
			return false;
		}
		Block block = blockItem.getBlock();
		if (block instanceof FallingBlock || block instanceof BaseEntityBlock || block == Blocks.TNT) {
			return false;
		}
		if (block == Blocks.CRAFTING_TABLE
				|| block == Blocks.CARTOGRAPHY_TABLE
				|| block == Blocks.FLETCHING_TABLE
				|| block == Blocks.SMITHING_TABLE
				|| block == Blocks.LOOM
				|| block == Blocks.STONECUTTER
				|| block == Blocks.GRINDSTONE) {
			return false;
		}
		BlockState state = block.defaultBlockState();
		if (state.canBeReplaced() || !state.isSolid()) {
			return false;
		}
		return Block.isShapeFullBlock(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
	}

	private static double[] movementDirection(Minecraft mc) {
		Vec3 velocity = mc.player.getDeltaMovement();
		double x = velocity.x;
		double z = velocity.z;
		if (x * x + z * z < 1.0E-4) {
			double radians = Math.toRadians(mc.player.getYRot());
			x = -Mth.sin(radians);
			z = Mth.cos(radians);
		}
		double length = Math.hypot(x, z);
		if (length < 1.0E-4) {
			return new double[] {0.0, 1.0};
		}
		return new double[] {x / length, z / length};
	}

	private boolean isSupport(Minecraft mc, BlockPos pos) {
		if (placedThisTick.contains(pos)) {
			return true;
		}
		BlockState state = mc.level.getBlockState(pos);
		return !state.canBeReplaced() && state.isSolid();
	}

	private static boolean isReplaceable(Minecraft mc, BlockPos pos) {
		return mc.level.getBlockState(pos).canBeReplaced();
	}

	private static boolean blocksPlayer(LocalPlayer player, BlockPos pos) {
		BlockPos feet = player.blockPosition();
		return pos.equals(feet) || pos.equals(feet.above());
	}

	private static void addUnique(List<BlockPos> positions, BlockPos pos) {
		if (!positions.contains(pos)) {
			positions.add(pos);
		}
	}
}
