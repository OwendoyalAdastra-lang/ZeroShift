package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.util.ArmSwing;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Breaks and replaces the nearest lectern until the librarian sells the book from {@link #targetEnchant}.
 * A match disables the module and leaves the lectern in place.
 */
public class VillagerRoller extends Module {
	private static final double RANGE = 4.5;

	public static String targetEnchant = "mending";

	private final NumberSetting maxEmeralds = new NumberSetting("Max Emeralds", this, 24.0, 1.0, 64.0, 1.0);
	private final NumberSetting actionDelay = new NumberSetting("Action Delay Ticks", this, 3.0, 1.0, 15.0, 1.0);
	private final BooleanSetting requireMaxLevel = new BooleanSetting("Require Max Level", this, true);

	private Phase phase = Phase.IDLE;
	private BlockPos lecternPos;
	private int wait;
	private int missed;
	private int previousSlot = -1;
	private boolean keepTrade;
	private boolean reported;

	public VillagerRoller() {
		super("VillagerRoller", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Automatically breaks & replaces a Lectern until a Librarian rolls your target Enchanted Book.");
		addSetting(maxEmeralds);
		addSetting(actionDelay);
		addSetting(requireMaxLevel);
	}

	/**
	 * @return false when the message must not be sent to public chat
	 */
	public static boolean handleChatCommand(String message) {
		if (message == null || message.length() < 7 || !message.regionMatches(true, 0, ".roller", 0, 7)) {
			return true;
		}
		if (message.length() > 7 && !Character.isWhitespace(message.charAt(7))) {
			return true;
		}
		String arg = message.length() <= 7 ? "" : message.substring(7).trim().toLowerCase(Locale.ROOT);
		Minecraft mc = Minecraft.getInstance();
		if (arg.isEmpty()) {
			if (mc.player != null) {
				mc.player.sendOverlayMessage(Component.literal(
						"[ZeroShift] Rolling for " + targetEnchant + ". Usage: .roller <enchantment>"));
			}
			return false;
		}
		targetEnchant = arg.split("\\s+")[0];
		if (mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal("[ZeroShift] Villager roller target: " + targetEnchant));
		}
		return false;
	}

	@Override
	public void onEnable() {
		phase = Phase.IDLE;
		lecternPos = null;
		wait = 0;
		missed = 0;
		reported = false;
		keepTrade = false;
	}

	@Override
	public void onDisable() {
		Minecraft mc = Minecraft.getInstance();
		if (!keepTrade) {
			if (mc.gameMode != null) {
				mc.gameMode.stopDestroyBlock();
			}
			restoreSlot(mc);
		} else {
			previousSlot = -1;
		}
		keepTrade = false;
		phase = Phase.IDLE;
		lecternPos = null;
		wait = 0;
		missed = 0;
		reported = false;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gameMode == null) {
			return;
		}
		if (mc.gui.screen() != null && !(mc.gui.screen() instanceof MerchantScreen)) {
			return;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		switch (phase) {
			case IDLE -> begin(mc);
			case OPEN_TRADE -> openTrade(mc);
			case CHECK_OFFERS -> checkOffers(mc);
			case BREAK_LECTERN -> breakLectern(mc);
			case PLACE_LECTERN -> placeLectern(mc);
		}
	}

	private void begin(Minecraft mc) {
		Villager villager = nearestVillager(mc);
		BlockPos lectern = nearestLectern(mc);
		if (villager == null || lectern == null) {
			report(mc, "Need a villager and a lectern within 4.5 blocks.");
			return;
		}
		reported = false;
		lecternPos = lectern;
		phase = Phase.OPEN_TRADE;
	}

	private void openTrade(Minecraft mc) {
		Villager villager = nearestVillager(mc);
		if (villager == null || lecternPos == null) {
			phase = Phase.IDLE;
			return;
		}
		mc.gameMode.interact(
				mc.player,
				villager,
				new EntityHitResult(villager, villager.getEyePosition()),
				InteractionHand.MAIN_HAND);
		missed = 0;
		phase = Phase.CHECK_OFFERS;
		wait = delay();
	}

	private void checkOffers(Minecraft mc) {
		if (!(mc.gui.screen() instanceof MerchantScreen merchantScreen)) {
			missed++;
			if (missed > delay()) {
				phase = Phase.OPEN_TRADE;
				missed = 0;
			}
			return;
		}
		MerchantOffers offers = merchantScreen.getMenu().getOffers();
		if (offers == null || offers.isEmpty()) {
			missed++;
			if (missed > Math.max(delay(), 5)) {
				reject(mc);
			}
			return;
		}
		int maxCost = (int) maxEmeralds.getValue();
		for (int i = 0; i < offers.size(); i++) {
			MerchantOffer offer = offers.get(i);
			ItemStack result = offer.getResult();
			int cost = offer.getCostA().getCount();
			if (!result.is(Items.ENCHANTED_BOOK) || cost > maxCost) {
				continue;
			}
			Match match = matchingEnchant(result);
			if (match != null) {
				succeed(mc.player, match.name, match.level, cost);
				return;
			}
		}
		reject(mc);
	}

	private void reject(Minecraft mc) {
		mc.player.closeContainer();
		missed = 0;
		reported = false;
		phase = Phase.BREAK_LECTERN;
		wait = delay();
	}

	private void breakLectern(Minecraft mc) {
		if (lecternPos == null) {
			phase = Phase.IDLE;
			return;
		}
		BlockState state = mc.level.getBlockState(lecternPos);
		if (state.isAir()) {
			mc.gameMode.stopDestroyBlock();
			phase = Phase.PLACE_LECTERN;
			return;
		}
		int axe = bestAxe(mc.player.getInventory(), state);
		if (!selectSlot(mc, axe)) {
			report(mc, "Put an axe in your hotbar.");
			return;
		}
		reported = false;
		Vec3 center = Vec3.atCenterOf(lecternPos);
		aim(mc.player, center);
		mc.gameMode.continueDestroyBlock(lecternPos, Direction.UP);
		ArmSwing.swing(mc.player, InteractionHand.MAIN_HAND);
	}

	private void placeLectern(Minecraft mc) {
		if (lecternPos == null) {
			phase = Phase.IDLE;
			return;
		}
		if (mc.level.getBlockState(lecternPos).getBlock() == Blocks.LECTERN) {
			phase = Phase.OPEN_TRADE;
			wait = delay();
			return;
		}
		int slot = lecternSlot(mc.player.getInventory());
		if (!selectSlot(mc, slot)) {
			report(mc, "Put a lectern in your hotbar.");
			return;
		}
		if (!placeAgainstNeighbor(mc, lecternPos)) {
			report(mc, "Lectern needs a solid block beside it.");
			return;
		}
		reported = false;
		wait = delay();
	}

	private void succeed(LocalPlayer player, String enchantName, int level, int cost) {
		player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0f, 1.0f);
		player.sendSystemMessage(Component.literal(
				"[ZeroShift] Found " + enchantName + " lvl " + level + " for " + cost + " emeralds!"));
		keepTrade = true;
		setEnabled(false);
	}

	private Match matchingEnchant(ItemStack result) {
		ItemEnchantments stored = result.get(DataComponents.STORED_ENCHANTMENTS);
		if (stored == null || stored.isEmpty()) {
			return null;
		}
		String want = targetEnchant.toLowerCase(Locale.ROOT);
		boolean any = want.equals("any");
		for (Holder<Enchantment> holder : stored.keySet()) {
			int level = stored.getLevel(holder);
			String name = enchantPath(holder);
			if (!any && !name.contains(want)) {
				continue;
			}
			if (requireMaxLevel.isEnabled() && level < holder.value().getMaxLevel()) {
				continue;
			}
			return new Match(name, level);
		}
		return null;
	}

	private static String enchantPath(Holder<Enchantment> holder) {
		String registered = holder.getRegisteredName();
		int colon = registered.indexOf(':');
		if (colon >= 0 && colon + 1 < registered.length()) {
			return registered.substring(colon + 1);
		}
		return registered;
	}

	private Villager nearestVillager(Minecraft mc) {
		double best = RANGE * RANGE;
		Villager nearest = null;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof Villager villager) || !villager.isAlive() || villager.isRemoved()) {
				continue;
			}
			double distance = mc.player.distanceToSqr(villager);
			if (distance <= best) {
				best = distance;
				nearest = villager;
			}
		}
		return nearest;
	}

	private BlockPos nearestLectern(Minecraft mc) {
		BlockPos origin = mc.player.blockPosition();
		double best = RANGE * RANGE;
		BlockPos nearest = null;
		for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-5, -5, -5), origin.offset(5, 5, 5))) {
			if (mc.level.getBlockState(pos).getBlock() != Blocks.LECTERN) {
				continue;
			}
			double distance = mc.player.distanceToSqr(Vec3.atCenterOf(pos));
			if (distance <= best) {
				best = distance;
				nearest = pos.immutable();
			}
		}
		return nearest;
	}

	private static int bestAxe(Inventory inventory, BlockState state) {
		int best = -1;
		float bestSpeed = -1.0f;
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!stack.typeHolder().is(ItemTags.AXES)) {
				continue;
			}
			float speed = stack.getDestroySpeed(state);
			if (speed > bestSpeed) {
				bestSpeed = speed;
				best = slot;
			}
		}
		return best;
	}

	private static int lecternSlot(Inventory inventory) {
		for (int slot = 0; slot < 9; slot++) {
			if (inventory.getItem(slot).is(Items.LECTERN)) {
				return slot;
			}
		}
		return -1;
	}

	private boolean selectSlot(Minecraft mc, int slot) {
		if (slot < 0) {
			return false;
		}
		Inventory inventory = mc.player.getInventory();
		if (inventory.getSelectedSlot() != slot) {
			if (previousSlot < 0) {
				previousSlot = inventory.getSelectedSlot();
			}
			inventory.setSelectedSlot(slot);
		}
		return true;
	}

	private void restoreSlot(Minecraft mc) {
		if (previousSlot < 0) {
			return;
		}
		if (mc.player != null) {
			mc.player.getInventory().setSelectedSlot(previousSlot);
		}
		previousSlot = -1;
	}

	private static boolean placeAgainstNeighbor(Minecraft mc, BlockPos pos) {
		for (Direction towardAir : Direction.values()) {
			BlockPos neighbor = pos.relative(towardAir);
			if (mc.level.getBlockState(neighbor).isAir()) {
				continue;
			}
			Direction face = towardAir.getOpposite();
			Vec3 hit = Vec3.atCenterOf(neighbor).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
			aim(mc.player, hit);
			mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, neighbor, false));
			ArmSwing.swing(mc.player, InteractionHand.MAIN_HAND);
			return true;
		}
		return false;
	}

	private static void aim(LocalPlayer player, Vec3 point) {
		Vec3 eyes = player.getEyePosition();
		double dx = point.x - eyes.x;
		double dy = point.y - eyes.y;
		double dz = point.z - eyes.z;
		float yaw = (float) Math.toDegrees(Mth.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		player.setYRot(yaw);
		player.setXRot(Mth.clamp(pitch, -90.0f, 90.0f));
	}

	private void report(Minecraft mc, String text) {
		if (reported || mc.player == null) {
			return;
		}
		reported = true;
		mc.player.sendOverlayMessage(Component.literal("[ZeroShift] " + text));
	}

	private int delay() {
		return Math.max(1, (int) actionDelay.getValue());
	}

	private enum Phase {
		IDLE,
		OPEN_TRADE,
		CHECK_OFFERS,
		BREAK_LECTERN,
		PLACE_LECTERN
	}

	private record Match(String name, int level) {
	}
}
