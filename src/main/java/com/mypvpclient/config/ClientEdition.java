package com.mypvpclient.config;

import com.mypvpclient.module.Module;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Which free jar is running. {@code -Dzeroshift.edition} overrides the
 * {@code zeroshift-edition.txt} resource written by the edition build tasks.
 */
public enum ClientEdition {
	LITE("ZeroShift Lite", "Lite"),
	PVP("ZeroShift PvP", "PvP"),
	FULL("ZeroShift Full", "Full"),
	DONUT("ZeroShift Donut", "Donut");

	private static final String PROPERTY = "zeroshift.edition";
	private static final ClientEdition ACTIVE = load();

	private final String displayName;
	private final String bracketName;

	ClientEdition(String displayName, String bracketName) {
		this.displayName = displayName;
		this.bracketName = bracketName;
	}

	public String displayName() {
		return displayName;
	}

	public String bracketName() {
		return bracketName;
	}

	public static ClientEdition active() {
		return ACTIVE;
	}

	public static String watermark(String gameVersion) {
		return "ZeroShift " + gameVersion + " [" + ACTIVE.bracketName + "]";
	}

	public static boolean isModuleAllowed(Module module) {
		if (module == null) {
			return false;
		}
		return switch (ACTIVE) {
			case FULL -> true;
			case PVP -> module.getCategory() != Module.Category.BLATANT;
			case LITE -> isLiteModule(module);
			case DONUT -> module.getCategory() == Module.Category.RENDER;
		};
	}

	private static boolean isLiteModule(Module module) {
		if (module.getCategory() == Module.Category.RENDER) {
			return true;
		}
		return switch (module.getName()) {
			case "AutoSprint", "Zoom", "Fullbright", "FreeLook", "Panic", "StaffDetector" -> true;
			default -> false;
		};
	}

	private static ClientEdition load() {
		ClientEdition fromProperty = parse(System.getProperty(PROPERTY));
		if (fromProperty != null) {
			return fromProperty;
		}
		ClientEdition fromResource = parse(readResource());
		if (fromResource != null) {
			return fromResource;
		}
		return FULL;
	}

	private static ClientEdition parse(String raw) {
		if (raw == null) {
			return null;
		}
		String text = raw.trim();
		if (text.isEmpty()) {
			return null;
		}
		try {
			return ClientEdition.valueOf(text.toUpperCase(java.util.Locale.ROOT));
		} catch (IllegalArgumentException ignored) {
			return null;
		}
	}

	private static String readResource() {
		try (InputStream in = ClientEdition.class.getResourceAsStream("/zeroshift-edition.txt")) {
			if (in == null) {
				return null;
			}
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
				return reader.readLine();
			}
		} catch (Exception ignored) {
			return null;
		}
	}
}
