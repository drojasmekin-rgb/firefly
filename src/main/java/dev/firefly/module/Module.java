package dev.firefly.module;

import dev.firefly.setting.Setting;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;

/** Base class for every toggle in the menu. */
public abstract class Module {
	private final String id;
	private final String name;
	private final String description;
	private final Category category;
	private final List<Setting> settings = new ArrayList<>();
	private boolean enabled;

	protected Module(String id, String name, String description, Category category) {
		this.id = id;
		this.name = name;
		this.description = description;
		this.category = category;
	}

	/** Adds a setting. The menu lists settings in the order they were added. */
	protected final <T extends Setting> T setting(T setting) {
		settings.add(setting);
		return setting;
	}

	public final String id() {
		return id;
	}

	public final String name() {
		return name;
	}

	public final String description() {
		return description;
	}

	public final Category category() {
		return category;
	}

	public final List<Setting> settings() {
		return settings;
	}

	public final boolean isEnabled() {
		return enabled;
	}

	public final void setEnabled(boolean enabled) {
		if (this.enabled == enabled) {
			return;
		}
		this.enabled = enabled;
		if (enabled) {
			onEnable();
		} else {
			onDisable();
		}
	}

	protected void onEnable() {
	}

	protected void onDisable() {
	}

	/** Runs every client tick (20 times a second) while the module is on. */
	public void onTick(MinecraftClient client) {
	}

	/** Files dropped onto this module's settings page. Returns whether they were used. */
	public boolean onFilesDropped(List<Path> files) {
		return false;
	}

	/** Short live text shown on the settings page. */
	public String status() {
		return enabled ? "On" : "Off";
	}
}
