package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

public class MaceSpoof extends Module {
	private static final double STEP = 8.0;

	private final NumberSetting spoofHeight = new NumberSetting("Spoof Height", this, 12.0, 3.0, 25.0, 1.0);
	private final BooleanSetting autoSwapMace = new BooleanSetting("Auto Swap Mace", this, true);
	private final BooleanSetting requireGround = new BooleanSetting("Require Ground", this, true);
	private int previousSlot = -1;
	private int restoreIn;

	public MaceSpoof() {
		super("MaceSpoof", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Spoofs vertical fall packets on flat ground so every Mace hit deals massive Smash damage.");
		addSetting(spoofHeight);
		addSetting(autoSwapMace);
		addSetting(requireGround);
		// Fires at the start of MultiPlayerGameMode.attack, before ServerboundAttackPacket.
		// Player.attack is too late: the attack packet is already on the wire.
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
		if (local.connection == null) {
			return;
		}
		double x = local.getX();
		double z = local.getZ();
		double startY = local.getY();
		double top = startY + spoofHeight.getValue();
		double y = startY;
		while (y < top - 1.0E-4) {
			y = Math.min(y + STEP, top);
			local.connection.send(new ServerboundMovePlayerPacket.Pos(x, y, z, false, false));
		}
		while (y > startY + 1.0E-4) {
			y = Math.max(y - STEP, startY);
			local.connection.send(new ServerboundMovePlayerPacket.Pos(x, y, z, false, false));
		}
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
