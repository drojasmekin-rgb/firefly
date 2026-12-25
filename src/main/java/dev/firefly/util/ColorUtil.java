package dev.firefly.util;

/** Colour maths with no Minecraft dependencies. Hue, saturation and value are all 0..1. */
public final class ColorUtil {
	private ColorUtil() {
	}

	/** Converts HSV to 0xRRGGBB. Hue wraps, so 1.1 is the same as 0.1. */
	public static int hsvToRgb(float hue, float saturation, float value) {
		float h = (hue - (float) Math.floor(hue)) * 6.0f;
		int sector = (int) h % 6;
		float f = h - (int) h;
		float p = value * (1.0f - saturation);
		float q = value * (1.0f - f * saturation);
		float t = value * (1.0f - (1.0f - f) * saturation);

		return switch (sector) {
			case 0 -> pack(value, t, p);
			case 1 -> pack(q, value, p);
			case 2 -> pack(p, value, t);
			case 3 -> pack(p, q, value);
			case 4 -> pack(t, p, value);
			default -> pack(value, p, q);
		};
	}

	/** Converts 0xRRGGBB to {hue, saturation, value}. */
	public static float[] rgbToHsv(int rgb) {
		float r = (rgb >> 16 & 0xFF) / 255.0f;
		float g = (rgb >> 8 & 0xFF) / 255.0f;
		float b = (rgb & 0xFF) / 255.0f;
		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float delta = max - min;

		float hue = 0.0f;
		if (delta > 0.0f) {
			if (max == r) {
				hue = (g - b) / delta;
			} else if (max == g) {
				hue = (b - r) / delta + 2.0f;
			} else {
				hue = (r - g) / delta + 4.0f;
			}
			hue /= 6.0f;
			if (hue < 0.0f) {
				hue += 1.0f;
			}
		}
		return new float[] {hue, max == 0.0f ? 0.0f : delta / max, max};
	}

	public static int withAlpha(int rgb, float alpha) {
		return Math.round(clamp01(alpha) * 255.0f) << 24 | rgb & 0xFFFFFF;
	}

	public static int opaque(int rgb) {
		return 0xFF000000 | rgb;
	}

	/** Blends two ARGB colours. */
	public static int mix(int from, int to, float amount) {
		float t = clamp01(amount);
		int result = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int a = from >>> shift & 0xFF;
			int b = to >>> shift & 0xFF;
			result |= Math.round(a + (b - a) * t) << shift;
		}
		return result;
	}

	public static float clamp01(float value) {
		return Math.max(0.0f, Math.min(1.0f, value));
	}

	private static int pack(float r, float g, float b) {
		return Math.round(r * 255.0f) << 16 | Math.round(g * 255.0f) << 8 | Math.round(b * 255.0f);
	}
}
