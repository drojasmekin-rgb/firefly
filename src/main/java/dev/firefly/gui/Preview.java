package dev.firefly.gui;

import dev.firefly.module.impl.HighlighterModule;
import dev.firefly.util.ColorUtil;
import net.minecraft.client.gui.DrawContext;

/** A tiny night scene that shows the current highlight, including through a stone wall. */
final class Preview {
	private static final int SKY_TOP = 0xFF141B33;
	private static final int SKY_BOTTOM = 0xFF33405F;
	private static final int GRASS = 0xFF4F7A3A;
	private static final int DIRT = 0xFF5B4433;
	private static final int STONE = 0xFF6E737B;
	private static final int STONE_DARK = 0xFF5D6269;

	/** Body parts as {x, y, width, height, colour} on a 16 by 32 pixel figure, like the player model. */
	private static final int[][] BODY = {
			{4, 0, 8, 2, 0xFF3A2A1C},
			{4, 2, 8, 6, 0xFFC08E6E},
			{4, 8, 8, 12, 0xFF2FA3A3},
			{0, 8, 4, 12, 0xFFB38263},
			{12, 8, 4, 12, 0xFFB38263},
			{4, 20, 8, 12, 0xFF3B3F8C},
	};

	private Preview() {
	}

	static void draw(DrawContext context, HighlighterModule module, int x, int y, int width, int height) {
		context.enableScissor(x, y, x + width, y + height);
		int ground = y + height - 14;
		context.fillGradient(x, y, x + width, ground, SKY_TOP, SKY_BOTTOM);
		context.fill(x, ground, x + width, ground + 4, GRASS);
		context.fill(x, ground + 4, x + width, y + height, DIRT);

		boolean glow = module.style.get() != HighlighterModule.Style.BOX;
		boolean box = module.style.get() != HighlighterModule.Style.GLOW;
		int front = module.currentRgb(0);
		int behind = module.currentRgb(3);

		// The right-hand figure stands behind the wall, so only its highlight shows there.
		int leftX = x + width / 4 - 8;
		int rightX = x + width * 3 / 4 - 8;
		int top = ground - 32;
		figure(context, leftX, top);
		figure(context, rightX, top);
		wall(context, rightX - 14, ground - 20, 44, 20);

		highlight(context, leftX, top, front, glow, box, module.boxFill.get() / 100.0f);
		highlight(context, rightX, top, behind, glow, box, module.boxFill.get() / 100.0f);
		context.disableScissor();
	}

	private static void figure(DrawContext context, int x, int y) {
		for (int[] part : BODY) {
			context.fill(x + part[0], y + part[1], x + part[0] + part[2], y + part[1] + part[3], part[4]);
		}
	}

	private static void wall(DrawContext context, int x, int y, int width, int height) {
		context.fill(x, y, x + width, y + height, STONE_DARK);
		for (int row = 0; row * 7 < height; row++) {
			int offset = row % 2 == 0 ? 0 : -6;
			for (int left = offset; left < width; left += 12) {
				int from = Math.max(0, left);
				int to = Math.min(width, left + 11);
				if (to > from) {
					context.fill(x + from, y + row * 7, x + to, Math.min(y + height, y + row * 7 + 6), STONE);
				}
			}
		}
	}

	private static void highlight(DrawContext context, int x, int y, int rgb, boolean glow, boolean box, float fill) {
		int line = ColorUtil.opaque(rgb);
		if (box) {
			int left = x - 3;
			int top = y - 3;
			int right = x + 19;
			int bottom = y + 32;
			context.fill(left, top, right, bottom, ColorUtil.withAlpha(rgb, fill));
			context.fill(left, top, right, top + 1, line);
			context.fill(left, bottom - 1, right, bottom, line);
			context.fill(left, top + 1, left + 1, bottom - 1, line);
			context.fill(right - 1, top + 1, right, bottom - 1, line);
		}
		if (glow) {
			// Outline of the head, arms and legs silhouette.
			context.fill(x + 3, y - 1, x + 13, y, line);
			context.fill(x + 3, y, x + 4, y + 8, line);
			context.fill(x + 12, y, x + 13, y + 8, line);
			context.fill(x - 1, y + 7, x + 4, y + 8, line);
			context.fill(x + 12, y + 7, x + 17, y + 8, line);
			context.fill(x - 1, y + 8, x, y + 21, line);
			context.fill(x + 16, y + 8, x + 17, y + 21, line);
			context.fill(x, y + 20, x + 4, y + 21, line);
			context.fill(x + 12, y + 20, x + 16, y + 21, line);
			context.fill(x + 3, y + 21, x + 4, y + 32, line);
			context.fill(x + 12, y + 21, x + 13, y + 32, line);
		}
	}
}
