package dev.firefly;

import dev.firefly.config.ConfigManager;
import dev.firefly.gui.BuilderHud;
import dev.firefly.gui.FireflyScreen;
import dev.firefly.module.ModuleManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FireflyClient implements ClientModInitializer {
	public static final String MOD_ID = "firefly";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static KeyBinding openGuiKey;

	@Override
	public void onInitializeClient() {
		ModuleManager.registerAll();
		ModuleManager.LITEMATIC_BUILDER.refreshFiles();
		ConfigManager.load();

		KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
		openGuiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.firefly.open_gui", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_ALT, category));

		HudElementRegistry.addLast(Identifier.of(MOD_ID, "builder"), BuilderHud::render);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openGuiKey.wasPressed()) {
				if (client.currentScreen == null) {
					client.setScreen(new FireflyScreen());
				}
			}

			ModuleManager.tick(client);
		});
	}

	/** The menu key. Players can rebind it in Options > Controls. */
	public static KeyBinding openGuiKey() {
		return openGuiKey;
	}
}
