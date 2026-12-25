package dev.firefly.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.firefly.FireflyClient;
import dev.firefly.module.Module;
import dev.firefly.module.ModuleManager;
import dev.firefly.setting.Setting;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.fabricmc.loader.api.FabricLoader;

/** Saves toggles and settings to config/firefly.json. */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private ConfigManager() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("firefly.json");
	}

	public static void load() {
		Path file = file();
		if (!Files.exists(file)) {
			return;
		}
		JsonObject root;
		try {
			root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		} catch (IOException | RuntimeException e) {
			FireflyClient.LOGGER.warn("Couldn't read {}, using default settings", file, e);
			return;
		}
		for (Module module : ModuleManager.all()) {
			if (root.get(module.id()) instanceof JsonObject saved) {
				loadModule(module, saved);
			}
		}
	}

	private static void loadModule(Module module, JsonObject saved) {
		for (Setting setting : module.settings()) {
			JsonElement value = setting.id() == null ? null : saved.get(setting.id());
			if (value == null) {
				continue;
			}
			try {
				setting.fromJson(value);
			} catch (RuntimeException e) {
				FireflyClient.LOGGER.warn("Ignoring bad value for {}.{}", module.id(), setting.id());
			}
		}
		JsonElement enabled = saved.get("enabled");
		if (enabled != null && enabled.isJsonPrimitive()) {
			module.setEnabled(enabled.getAsBoolean());
		}
	}

	public static void save() {
		JsonObject root = new JsonObject();
		for (Module module : ModuleManager.all()) {
			JsonObject saved = new JsonObject();
			saved.addProperty("enabled", module.isEnabled());
			for (Setting setting : module.settings()) {
				if (setting.id() != null) {
					saved.add(setting.id(), setting.toJson());
				}
			}
			root.add(module.id(), saved);
		}

		Path file = file();
		Path temp = file.resolveSibling("firefly.json.tmp");
		try {
			Files.createDirectories(file.getParent());
			// Write to a temp file first, so a crash mid-save can't leave a half-written config.
			Files.writeString(temp, GSON.toJson(root));
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			FireflyClient.LOGGER.warn("Couldn't save {}", file, e);
		}
	}
}
