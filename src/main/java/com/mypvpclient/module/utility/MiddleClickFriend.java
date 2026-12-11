package com.mypvpclient.module.utility;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.util.ClientKeys;
import com.mypvpclient.util.FriendManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

public class MiddleClickFriend extends Module {
	private final BooleanSetting notify = new BooleanSetting("Notify", this, true);
	private boolean wasMiddle;

	public MiddleClickFriend() {
		super("MiddleClickFriend", Category.UTILITY, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Middle-click any player to add or remove them as a friend.");
		addSetting(notify);
	}

	@Override
	public void onDisable() {
		wasMiddle = false;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getWindow() == null) {
			return;
		}
		boolean down = ClientKeys.isMiddleDown();
		boolean pressed = down && !wasMiddle;
		wasMiddle = down;
		if (!pressed || mc.gui.screen() != null) {
			return;
		}
		if (!(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Player target) || target == mc.player) {
			return;
		}
		String name = target.getName().getString();
		boolean added = FriendManager.toggleFriend(name);
		if (notify.isEnabled()) {
			String action = added ? "Added friend: " : "Removed friend: ";
			mc.player.sendOverlayMessage(Component.literal("[ZeroShift] " + action + name));
		}
	}
}
