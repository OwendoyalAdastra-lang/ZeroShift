package com.mypvpclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.setting.Setting;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;

public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private ConfigManager() {
	}

	public static Path path() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("mypvpclient.json");
	}

	public static void load() {
		Path path = path();
		if (!Files.isRegularFile(path)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			JsonElement parsed = GSON.fromJson(reader, JsonElement.class);
			if (parsed == null || !parsed.isJsonObject()) {
				return;
			}
			JsonObject root = parsed.getAsJsonObject();
			if (!root.has("modules") || !root.get("modules").isJsonObject()) {
				return;
			}
			JsonObject modules = root.getAsJsonObject("modules");
			for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
				Module module = ModuleManager.MODULES.get(i);
				if (!modules.has(module.getName()) || !modules.get(module.getName()).isJsonObject()) {
					continue;
				}
				try {
					readModule(module, modules.getAsJsonObject(module.getName()));
				} catch (RuntimeException ignored) {
					// One bad module entry should not drop the rest of the file.
				}
			}
		} catch (Exception ignored) {
			// A missing or unreadable config keeps the in-code defaults.
		}
	}

	public static void save() {
		JsonObject modules = new JsonObject();
		for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
			Module module = ModuleManager.MODULES.get(i);
			JsonObject data = new JsonObject();
			data.addProperty("enabled", module.isEnabled());
			data.addProperty("keybind", module.getKeybind());
			if (module.storesHudPosition() && module.hasHudPosition()) {
				data.addProperty("hudX", module.getHudX());
				data.addProperty("hudY", module.getHudY());
			}
			JsonObject settings = new JsonObject();
			for (int s = 0; s < module.getSettings().size(); s++) {
				Setting setting = module.getSettings().get(s);
				if (setting instanceof NumberSetting number) {
					settings.addProperty(setting.getName(), number.getValue());
				} else if (setting instanceof BooleanSetting toggle) {
					settings.addProperty(setting.getName(), toggle.isEnabled());
				}
			}
			data.add("settings", settings);
			modules.add(module.getName(), data);
		}
		JsonObject root = new JsonObject();
		root.add("modules", modules);

		Path path = path();
		try {
			Path parent = path.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
				GSON.toJson(root, writer);
			}
		} catch (IOException ignored) {
			// Shutdown and GUI close still proceed if the file cannot be written.
		}
	}

	private static void readModule(Module module, JsonObject data) {
		if (data.has("enabled") && data.get("enabled").isJsonPrimitive() && data.getAsJsonPrimitive("enabled").isBoolean()) {
			module.setEnabled(data.get("enabled").getAsBoolean());
		}
		if (data.has("keybind") && data.get("keybind").isJsonPrimitive() && data.getAsJsonPrimitive("keybind").isNumber()) {
			module.setKeybind(data.get("keybind").getAsInt());
		}
		if (module.storesHudPosition()
				&& data.has("hudX") && data.get("hudX").isJsonPrimitive() && data.getAsJsonPrimitive("hudX").isNumber()
				&& data.has("hudY") && data.get("hudY").isJsonPrimitive() && data.getAsJsonPrimitive("hudY").isNumber()) {
			module.setHudPosition(data.get("hudX").getAsInt(), data.get("hudY").getAsInt());
		}
		if (!data.has("settings") || !data.get("settings").isJsonObject()) {
			return;
		}
		JsonObject settings = data.getAsJsonObject("settings");
		for (int i = 0; i < module.getSettings().size(); i++) {
			Setting setting = module.getSettings().get(i);
			if (!settings.has(setting.getName()) || !settings.get(setting.getName()).isJsonPrimitive()) {
				continue;
			}
			JsonPrimitive value = settings.getAsJsonPrimitive(setting.getName());
			if (setting instanceof NumberSetting number && value.isNumber()) {
				number.setValue(value.getAsDouble());
			} else if (setting instanceof BooleanSetting toggle && value.isBoolean()) {
				toggle.setEnabled(value.getAsBoolean());
			}
		}
	}
}
