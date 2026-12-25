package dev.firefly.gui;

import dev.firefly.module.ModuleManager;
import dev.firefly.module.impl.builder.LitematicBuilderModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

/** Build progress at the top of the screen. */
public final class BuilderHud {
	private static final int WIDTH = 176;
	private static final int HEIGHT = 40;

	private BuilderHud() {
	}

	public static void render(DrawContext context, RenderTickCounter tickCounter) {
		LitematicBuilderModule builder = ModuleManager.LITEMATIC_BUILDER;
		MinecraftClient client = MinecraftClient.getInstance();
		if (!builder.isEnabled() || !builder.isPlaced() || client.currentScreen instanceof FireflyScreen) {
			return;
		}
		TextRenderer font = client.textRenderer;
		int x = (context.getScaledWindowWidth() - WIDTH) / 2;
		int y = 6;
		int total = builder.blocksTotal();
		float progress = total == 0 ? 0.0f : builder.blocksDone() / (float) total;

		Draw.roundRect(context, x - 1, y - 1, WIDTH + 2, HEIGHT + 2, 8, Theme.BORDER);
		Draw.roundRect(context, x, y, WIDTH, HEIGHT, 7, Theme.PANEL);
		String count = String.format("%,d / %,d", builder.blocksDone(), total);
		int countWidth = font.getWidth(count);
		Draw.text(context, font, Draw.fit(font, builder.schematicName(), WIDTH - countWidth - 26), x + 9, y + 7, Theme.TEXT);
		Draw.text(context, font, count, x + WIDTH - 9 - countWidth, y + 7, Theme.TEXT_DIM);
		Draw.roundRect(context, x + 9, y + 19, WIDTH - 18, 4, 2, Theme.CONTROL);
		int filled = Math.round(progress * (WIDTH - 18));
		if (filled > 0) {
			Draw.roundRect(context, x + 9, y + 19, filled, 4, 2, Theme.ACCENT);
		}
		Draw.text(context, font, Draw.fit(font, builder.status(), WIDTH - 18), x + 9, y + 27, Theme.TEXT_DIM);
	}
}
