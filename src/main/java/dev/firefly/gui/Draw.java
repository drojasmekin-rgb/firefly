package dev.firefly.gui;

import dev.firefly.util.ColorUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/** Small drawing helpers on top of {@link DrawContext}. */
final class Draw {
	/** A smooth white disc. Tinted quarters of it make the rounded corners. */
	private static final Identifier DISC = Identifier.of("firefly", "textures/gui/disc.png");
	private static final int DISC_SIZE = 64;
	private static final int HALF = DISC_SIZE / 2;

	private Draw() {
	}

	static void roundRect(DrawContext context, int x, int y, int width, int height, int radius, int color) {
		int r = Math.min(radius, Math.min(width, height) / 2);
		int right = x + width;
		int bottom = y + height;
		corner(context, x, y, r, 0, 0, color);
		corner(context, right - r, y, r, HALF, 0, color);
		corner(context, x, bottom - r, r, 0, HALF, color);
		corner(context, right - r, bottom - r, r, HALF, HALF, color);
		if (width > 2 * r) {
			context.fill(x + r, y, right - r, bottom, color);
		}
		if (height > 2 * r) {
			context.fill(x, y + r, x + r, bottom - r, color);
			context.fill(right - r, y + r, right, bottom - r, color);
		}
	}

	private static void corner(DrawContext context, int x, int y, int radius, int u, int v, int color) {
		context.drawTexture(RenderPipelines.GUI_TEXTURED, DISC, x, y, u, v, radius, radius,
				HALF, HALF, DISC_SIZE, DISC_SIZE, color);
	}

	static void circle(DrawContext context, int centerX, int centerY, int radius, int color) {
		roundRect(context, centerX - radius, centerY - radius, radius * 2, radius * 2, radius, color);
	}

	/** The game only has vertical gradients, so this turns one on its side. */
	static void horizontalGradient(DrawContext context, int x, int y, int width, int height, int left, int right) {
		context.getMatrices().pushMatrix();
		context.getMatrices().translate(x, y + height);
		context.getMatrices().rotate((float) (-Math.PI / 2.0));
		context.fillGradient(0, 0, height, width, left, right);
		context.getMatrices().popMatrix();
	}

	/** Every hue from left to right. Six straight blends reproduce the spectrum exactly. */
	static void hueBar(DrawContext context, int x, int y, int width, int height) {
		for (int i = 0; i < 6; i++) {
			int start = x + width * i / 6;
			int end = x + width * (i + 1) / 6;
			horizontalGradient(context, start, y, end - start, height,
					ColorUtil.opaque(ColorUtil.hsvToRgb(i / 6.0f, 1.0f, 1.0f)),
					ColorUtil.opaque(ColorUtil.hsvToRgb((i + 1) / 6.0f, 1.0f, 1.0f)));
		}
	}

	static void text(DrawContext context, TextRenderer font, String text, int x, int y, int color) {
		context.drawText(font, text, x, y, color, false);
	}

	/** Text cut to fit, with an ellipsis if anything was lost. */
	static String fit(TextRenderer font, String text, int width) {
		if (font.getWidth(text) <= width) {
			return text;
		}
		return font.trimToWidth(text, Math.max(0, width - font.getWidth("..."))).stripTrailing() + "...";
	}
}
