package dev.firefly.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import dev.firefly.util.ColorUtil;

/**
 * A colour kept as hue, saturation and value rather than RGB, so dragging through grey or black
 * in the picker doesn't lose the hue.
 */
public final class ColorSetting extends Setting {
	private final int[] swatches;
	private float hue;
	private float saturation;
	private float value;

	/** The first swatch is the default colour. */
	public ColorSetting(String id, String label, int... swatches) {
		super(id, label);
		this.swatches = swatches;
		setRgb(swatches[0]);
	}

	public int rgb() {
		return ColorUtil.hsvToRgb(hue, saturation, value);
	}

	public void setRgb(int rgb) {
		float[] hsv = ColorUtil.rgbToHsv(rgb);
		hue = hsv[0];
		saturation = hsv[1];
		value = hsv[2];
	}

	public float hue() {
		return hue;
	}

	public float saturation() {
		return saturation;
	}

	public float value() {
		return value;
	}

	public void setHue(float hue) {
		this.hue = ColorUtil.clamp01(hue);
	}

	public void setSaturationAndValue(float saturation, float value) {
		this.saturation = ColorUtil.clamp01(saturation);
		this.value = ColorUtil.clamp01(value);
	}

	public int[] swatches() {
		return swatches;
	}

	@Override
	public JsonElement toJson() {
		JsonArray array = new JsonArray();
		array.add(hue);
		array.add(saturation);
		array.add(value);
		return array;
	}

	@Override
	public void fromJson(JsonElement json) {
		JsonArray array = json.getAsJsonArray();
		float h = array.get(0).getAsFloat();
		float s = array.get(1).getAsFloat();
		float v = array.get(2).getAsFloat();
		setHue(h);
		setSaturationAndValue(s, v);
	}
}
