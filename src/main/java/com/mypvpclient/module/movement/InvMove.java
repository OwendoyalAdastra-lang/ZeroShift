package com.mypvpclient.module.movement;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.util.ClientKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractCommandBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.world.entity.player.Input;
import org.lwjgl.glfw.GLFW;

public class InvMove extends Module {
	private final BooleanSetting allowJump = new BooleanSetting("Allow Jump", this, true);
	private final BooleanSetting allowSprint = new BooleanSetting("Allow Sprint", this, true);

	public InvMove() {
		super("InvMove", Category.MOVEMENT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Lets you walk and jump while inventory or ClickGUI is open.");
		addSetting(allowJump);
		addSetting(allowSprint);
	}

	public static Input override(Input current) {
		InvMove module = ModuleManager.getModule(InvMove.class);
		if (module == null || !module.isEnabled()) {
			return null;
		}
		Minecraft mc = Minecraft.getInstance();
		Screen screen = mc.gui.screen();
		if (screen == null || isTextScreen(screen) || mc.getWindow() == null) {
			return null;
		}
		boolean forward = ClientKeys.isKeyDown(GLFW.GLFW_KEY_W);
		boolean backward = ClientKeys.isKeyDown(GLFW.GLFW_KEY_S);
		boolean left = ClientKeys.isKeyDown(GLFW.GLFW_KEY_A);
		boolean right = ClientKeys.isKeyDown(GLFW.GLFW_KEY_D);
		boolean jump = module.allowJump.isEnabled() && ClientKeys.isKeyDown(GLFW.GLFW_KEY_SPACE);
		boolean sprint = module.allowSprint.isEnabled() && current.sprint();
		return new Input(forward, backward, left, right, jump, current.shift(), sprint);
	}

	private static boolean isTextScreen(Screen screen) {
		return screen instanceof ChatScreen
			|| screen instanceof BookEditScreen
			|| screen instanceof AbstractSignEditScreen
			|| screen instanceof AbstractCommandBlockEditScreen;
	}
}
