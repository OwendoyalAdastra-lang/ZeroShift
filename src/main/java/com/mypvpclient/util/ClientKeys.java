package com.mypvpclient.util;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import net.minecraft.client.Minecraft;

/**
 * 26.2 polls keys with GLFW codes. 26.3 removed GLFW and polls SDL scancodes
 * through {@code InputConstants.isKeyDown(int)}. Saved binds stay GLFW codes.
 * The handle is chosen once so this class never hard-links either overload.
 */
public final class ClientKeys {
	private static final int GLFW_LAST = 348;
	private static final int[] TO_SDL = new int[GLFW_LAST + 1];
	private static final int[] TO_GLFW = new int[512];
	private static final int[] BUTTON_TO_SDL = {1, 3, 2, 4, 5, 6, 7, 8};
	private static final int[] BUTTON_TO_GLFW = new int[9];

	private static final MethodHandle SDL_DOWN;
	private static final MethodHandle GLFW_DOWN;
	private static final boolean SDL;

	static {
		Arrays.fill(TO_SDL, -1);
		Arrays.fill(TO_GLFW, -1);
		Arrays.fill(BUTTON_TO_GLFW, -1);
		for (int i = 0; i < 26; i++) {
			link(65 + i, 4 + i);
		}
		for (int i = 0; i < 9; i++) {
			link(49 + i, 30 + i);
		}
		link(48, 39);
		link(32, 44);
		link(39, 52);
		link(44, 54);
		link(45, 45);
		link(46, 55);
		link(47, 56);
		link(59, 51);
		link(61, 46);
		link(91, 47);
		link(92, 49);
		link(93, 48);
		link(96, 53);
		link(256, 41);
		link(257, 40);
		link(258, 43);
		link(259, 42);
		link(260, 73);
		link(261, 76);
		link(262, 79);
		link(263, 80);
		link(264, 81);
		link(265, 82);
		link(266, 75);
		link(267, 78);
		link(268, 74);
		link(269, 77);
		link(280, 57);
		link(281, 71);
		link(282, 83);
		link(283, 70);
		link(284, 72);
		for (int i = 0; i < 12; i++) {
			link(290 + i, 58 + i);
		}
		for (int i = 0; i < 12; i++) {
			link(302 + i, 104 + i);
		}
		link(320, 98);
		for (int i = 0; i < 9; i++) {
			link(321 + i, 89 + i);
		}
		link(330, 220);
		link(332, 85);
		link(334, 87);
		link(335, 88);
		link(336, 103);
		link(340, 225);
		link(341, 224);
		link(342, 226);
		link(343, 227);
		link(344, 229);
		link(345, 228);
		link(346, 230);
		link(347, 231);
		for (int i = 0; i < BUTTON_TO_SDL.length; i++) {
			int sdl = BUTTON_TO_SDL[i];
			if (sdl >= 0 && sdl < BUTTON_TO_GLFW.length) {
				BUTTON_TO_GLFW[sdl] = i;
			}
		}

		MethodHandles.Lookup lookup = MethodHandles.publicLookup();
		MethodHandle sdl = null;
		MethodHandle glfw = null;
		try {
			sdl = lookup.findStatic(
					InputConstants.class,
					"isKeyDown",
					MethodType.methodType(boolean.class, int.class));
		} catch (NoSuchMethodException | IllegalAccessException ignored) {
			// 26.2 still takes a Window.
		}
		if (sdl == null) {
			try {
				glfw = lookup.findStatic(
						InputConstants.class,
						"isKeyDown",
						MethodType.methodType(boolean.class, Window.class, int.class));
			} catch (NoSuchMethodException | IllegalAccessException ignored) {
				glfw = null;
			}
		}
		SDL_DOWN = sdl;
		GLFW_DOWN = glfw;
		SDL = sdl != null;
	}

	private ClientKeys() {
	}

	/** GLFW key code. False when the code is unknown or the window is gone. */
	public static boolean isKeyDown(int glfwKey) {
		if (glfwKey < 0) {
			return false;
		}
		try {
			if (SDL_DOWN != null) {
				if (glfwKey >= TO_SDL.length) {
					return false;
				}
				int scan = TO_SDL[glfwKey];
				if (scan < 0) {
					return false;
				}
				return (boolean) SDL_DOWN.invokeExact(scan);
			}
			if (GLFW_DOWN != null) {
				Window window = Minecraft.getInstance().getWindow();
				if (window == null) {
					return false;
				}
				return (boolean) GLFW_DOWN.invokeExact(window, glfwKey);
			}
		} catch (Throwable ignored) {
			return false;
		}
		return false;
	}

	public static boolean isMiddleDown() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft != null && minecraft.mouseHandler != null && minecraft.mouseHandler.isMiddlePressed();
	}

	/** KeyEvent.key() to the GLFW code stored in config. */
	public static int toGlfwKey(int nativeKey) {
		if (!SDL) {
			return nativeKey;
		}
		if (nativeKey < 0 || nativeKey >= TO_GLFW.length) {
			return -1;
		}
		return TO_GLFW[nativeKey];
	}

	/** MouseButtonEvent.button() to the GLFW button code. */
	public static int toGlfwButton(int nativeButton) {
		if (!SDL) {
			return nativeButton;
		}
		if (nativeButton < 0 || nativeButton >= BUTTON_TO_GLFW.length) {
			return -1;
		}
		return BUTTON_TO_GLFW[nativeButton];
	}

	/** GLFW code back to the native code KeyMapping.matches expects. */
	public static int toNativeKey(int glfwKey) {
		if (!SDL) {
			return glfwKey;
		}
		if (glfwKey < 0 || glfwKey >= TO_SDL.length) {
			return glfwKey;
		}
		int scan = TO_SDL[glfwKey];
		return scan < 0 ? glfwKey : scan;
	}

	public static String keyName(int glfwKey) {
		if (glfwKey < 0) {
			return "NONE";
		}
		if (glfwKey >= 65 && glfwKey <= 90) {
			return Character.toString((char) glfwKey);
		}
		if (glfwKey >= 48 && glfwKey <= 57) {
			return Character.toString((char) glfwKey);
		}
		if (glfwKey >= 290 && glfwKey <= 314) {
			return "F" + (glfwKey - 289);
		}
		if (glfwKey >= 320 && glfwKey <= 329) {
			return "NUM" + (glfwKey - 320);
		}
		return switch (glfwKey) {
			case 32 -> "SPACE";
			case 39 -> "'";
			case 44 -> ",";
			case 45 -> "-";
			case 46 -> ".";
			case 47 -> "/";
			case 59 -> ";";
			case 61 -> "=";
			case 91 -> "[";
			case 92 -> "\\";
			case 93 -> "]";
			case 96 -> "`";
			case 256 -> "ESC";
			case 257 -> "ENTER";
			case 258 -> "TAB";
			case 259 -> "BACK";
			case 260 -> "INS";
			case 261 -> "DEL";
			case 262 -> "RIGHT";
			case 263 -> "LEFT";
			case 264 -> "DOWN";
			case 265 -> "UP";
			case 266 -> "PGUP";
			case 267 -> "PGDN";
			case 268 -> "HOME";
			case 269 -> "END";
			case 280 -> "CAPS";
			case 281 -> "SCROLL";
			case 282 -> "NUMLOCK";
			case 283 -> "PRINT";
			case 284 -> "PAUSE";
			case 330 -> "NUM.";
			case 332 -> "NUM*";
			case 334 -> "NUM+";
			case 335 -> "NUMENTER";
			case 336 -> "NUM=";
			case 340 -> "LSHIFT";
			case 341 -> "LCTRL";
			case 342 -> "LALT";
			case 343 -> "LSUPER";
			case 344 -> "RSHIFT";
			case 345 -> "RCTRL";
			case 346 -> "RALT";
			case 347 -> "RSUPER";
			default -> "KEY " + glfwKey;
		};
	}

	private static void link(int glfw, int sdl) {
		if (glfw >= 0 && glfw < TO_SDL.length) {
			TO_SDL[glfw] = sdl;
		}
		if (sdl >= 0 && sdl < TO_GLFW.length) {
			TO_GLFW[sdl] = glfw;
		}
	}
}
