package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class MaceSpoof extends Module {
	// One ascent has to stay under the per-packet speed limit (distance squared 100, about 10 blocks).
	private static final double MAX_RISE = 9.0;
	// Smash needs fallDistance above 1.5. A shorter column is left as a normal swing.
	private static final double MIN_RISE = 2.0;
	private static final double HEAD_CLEARANCE = 0.05;

	private final NumberSetting spoofHeight = new NumberSetting("Spoof Height", this, 8.0, 3.0, 9.0, 1.0);
	private final BooleanSetting autoSwapMace = new BooleanSetting("Auto Swap Mace", this, true);
	private final BooleanSetting requireGround = new BooleanSetting("Require Ground", this, true);
	private int previousSlot = -1;
	private int restoreIn;

	public MaceSpoof() {
		super("MaceSpoof", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Sends one rise and one drop before the hit so a grounded mace swing counts as a smash.");
		addSetting(spoofHeight);
		addSetting(autoSwapMace);
		addSetting(requireGround);
		// After ensureHasSentCarriedItem, before ServerboundAttackPacket. PASS lets that attack follow.
		AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
			beforeAttack(player, target);
			return InteractionResult.PASS;
		});
	}

	public static void beforeAttack(Player player, Entity target) {
		MaceSpoof module = ModuleManager.getModule(MaceSpoof.class);
		if (module != null && module.isEnabled()) {
			module.spoof(player, target);
		}
	}

	@Override
	public void onDisable() {
		restoreNow();
	}

	@Override
	public void onTick() {
		if (restoreIn <= 0) {
			return;
		}
		restoreIn--;
		if (restoreIn == 0) {
			restoreNow();
		}
	}

	private void spoof(Player player, Entity target) {
		if (!(player instanceof LocalPlayer local) || !(target instanceof LivingEntity)) {
			return;
		}
		if (requireGround.isEnabled() && !local.onGround()) {
			return;
		}
		Inventory inventory = local.getInventory();
		boolean holding = inventory.getSelectedItem().is(Items.MACE);
		int maceSlot = holding ? inventory.getSelectedSlot() : findHotbar(inventory, Items.MACE);
		if (!holding && !autoSwapMace.isEnabled()) {
			return;
		}
		if (maceSlot < 0) {
			return;
		}
		if (!holding) {
			previousSlot = inventory.getSelectedSlot();
			inventory.setSelectedSlot(maceSlot);
			restoreIn = 1;
		}
		if (local.connection == null || local.level() == null || local.isFallFlying()) {
			return;
		}
		if (!holding) {
			local.connection.send(new ServerboundSetCarriedItemPacket(maceSlot));
		}
		double rise = openRise(local);
		if (rise < MIN_RISE) {
			return;
		}
		double x = local.getX();
		double z = local.getZ();
		double startY = local.getY();
		// 26.3 disconnects on a second position packet before ClientTickEnd. The drop is what adds fall.
		local.connection.send(new ServerboundMovePlayerPacket.Pos(x, startY + rise, z, false, false));
		local.connection.send(ServerboundClientTickEndPacket.INSTANCE);
		local.connection.send(new ServerboundMovePlayerPacket.Pos(x, startY, z, false, false));
	}

	private double openRise(LocalPlayer local) {
		double wanted = Math.min(spoofHeight.getValue(), MAX_RISE);
		Vec3 from = new Vec3(local.getX(), local.getY() + local.getBbHeight(), local.getZ());
		Vec3 to = from.add(0.0, wanted, 0.0);
		BlockHitResult hit = local.level().clip(new ClipContext(
			from,
			to,
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			local
		));
		double open = wanted;
		if (hit.getType() == HitResult.Type.BLOCK) {
			open = hit.getLocation().y - from.y - HEAD_CLEARANCE;
		}
		if (open > MAX_RISE) {
			open = MAX_RISE;
		}
		return open;
	}

	private void restoreNow() {
		restoreIn = 0;
		if (previousSlot < 0) {
			return;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			player.getInventory().setSelectedSlot(previousSlot);
		}
		previousSlot = -1;
	}

	static int findHotbar(Inventory inventory, Item item) {
		for (int slot = 0; slot < 9; slot++) {
			if (inventory.getItem(slot).is(item)) {
				return slot;
			}
		}
		return -1;
	}
}
