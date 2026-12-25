package dev.firefly.module;

import dev.firefly.module.impl.HighlighterModule;
import dev.firefly.module.impl.builder.LitematicBuilderModule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;

public final class ModuleManager {
	private static final List<Module> MODULES = new ArrayList<>();

	public static final HighlighterModule HIGHLIGHTER = new HighlighterModule();
	public static final LitematicBuilderModule LITEMATIC_BUILDER = new LitematicBuilderModule();

	private ModuleManager() {
	}

	/** Add new modules here. The menu and the config file pick them up on their own. */
	public static void registerAll() {
		MODULES.add(HIGHLIGHTER);
		MODULES.add(LITEMATIC_BUILDER);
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

	public static void drawWorld(Frustum frustum, float tickProgress) {
		for (Module module : MODULES) {
			if (module.isEnabled() && module instanceof WorldOverlay overlay) {
				overlay.drawWorld(frustum, tickProgress);
			}
		}
	}
}
