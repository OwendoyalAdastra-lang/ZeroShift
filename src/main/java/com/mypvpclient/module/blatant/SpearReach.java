package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.combat.SpearItems;
import com.mypvpclient.util.SpearStab;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * A spear stab is a server ray of about 4.5 blocks. To hit farther, the server
 * position is walked along the look in hops that stay under the 10-block packet
 * limit, the stab is sent there, then the position is walked back. The camera
 * never moves. 26.3 drops a second position packet sent before a tick end.
 */
public class SpearReach extends Module {
	/** Far enough to cover every entity the client has loaded. */
	private static final double REACH = 512.0;
	/** Distance squared per move packet has to stay under 100. */
	private static final double STEP = 8.0;
	/** Inside the spear's 2 to 4.5 window, so the server ray still connects. */
	private static final double STAND_OFF = 3.0;

	public SpearReach() {
		super("SpearReach", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Stabs any loaded target along your look. Far hits hop the server to them and back.");
	}

	@Override
	public void onPreTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
			return;
		}
		if (player.isUsingItem() || player.connection == null) {
			return;
		}
		ItemStack stack = player.getMainHandItem();
		if (!(stack.get(DataComponents.PIERCING_WEAPON) instanceof PiercingWeapon piercing)) {
			return;
		}
		AttackRange weapon = player.getAttackRangeWith(stack);
		if (weapon == null) {
			return;
		}
		LivingEntity target = SpearItems.alongLook(player, REACH);
		if (target == null) {
			return;
		}
		if (player.cannotAttackWithItem(stack, 0)) {
			return;
		}
		if (weapon.isInRange(player, target.getBoundingBox(), 0.0)) {
			stab(mc, player, stack, piercing);
			return;
		}
		Vec3 look = player.getLookAngle();
		double along = target.getBoundingBox().getCenter().subtract(player.getEyePosition()).dot(look);
		double travel = along - STAND_OFF;
		if (travel <= 0.5) {
			return;
		}
		Vec3 start = player.position();
		Vec3 stand = start.add(look.scale(travel));
		List<Vec3> outbound = hops(start, stand);
		List<Vec3> back = hops(stand, start);
		for (int i = 0; i < outbound.size(); i++) {
			hop(player, outbound.get(i));
		}
		stab(mc, player, stack, piercing);
		for (int i = 0; i < back.size(); i++) {
			hop(player, back.get(i));
		}
	}

	private static void stab(Minecraft mc, LocalPlayer player, ItemStack stack, PiercingWeapon piercing) {
		SpearStab.stab(mc.gameMode, player, stack, piercing);
	}

	private static void hop(LocalPlayer player, Vec3 point) {
		player.connection.send(new ServerboundMovePlayerPacket.Pos(point.x, point.y, point.z, false, false));
		player.connection.send(ServerboundClientTickEndPacket.INSTANCE);
	}

	private static List<Vec3> hops(Vec3 from, Vec3 to) {
		List<Vec3> points = new ArrayList<>();
		Vec3 delta = to.subtract(from);
		double length = delta.length();
		if (length < 1.0e-3) {
			points.add(to);
			return points;
		}
		Vec3 direction = delta.scale(1.0 / length);
		double walked = 0.0;
		while (walked + STEP < length - 1.0e-3) {
			walked += STEP;
			points.add(from.add(direction.scale(walked)));
		}
		points.add(to);
		return points;
	}
}
