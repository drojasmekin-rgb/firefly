package dev.firefly.module;

import dev.firefly.module.impl.HighlighterModule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.MinecraftClient;

public final class ModuleManager {
	private static final List<Module> MODULES = new ArrayList<>();

	public static final HighlighterModule HIGHLIGHTER = new HighlighterModule();

	private ModuleManager() {
	}

	/** Add new modules here. The menu and the config file pick them up on their own. */
	public static void registerAll() {
		MODULES.add(HIGHLIGHTER);
	}

	public static List<Module> all() {
		return Collections.unmodifiableList(MODULES);
	}

	public static void tick(MinecraftClient client) {
		for (Module module : MODULES) {
			if (module.isEnabled()) {
				module.onTick(client);
			}
		}
	}
}
