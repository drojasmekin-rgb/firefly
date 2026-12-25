package dev.firefly.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public final class IntSetting extends Setting {
	private final int min;
	private final int max;
	private final int step;
	private final String suffix;
	private int value;

	public IntSetting(String id, String label, int defaultValue, int min, int max, int step, String suffix) {
		super(id, label);
		this.min = min;
		this.max = max;
		this.step = step;
		this.suffix = suffix;
		this.value = defaultValue;
	}

	public int get() {
		return value;
	}

	public void set(int newValue) {
		int snapped = min + Math.round((newValue - min) / (float) step) * step;
		value = Math.max(min, Math.min(max, snapped));
	}

	/** Position along the slider, 0..1. */
	public float fraction() {
		return (value - min) / (float) (max - min);
	}

	public void setFraction(float fraction) {
		set(Math.round(min + fraction * (max - min)));
	}

	public String display() {
		return value + suffix;
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement json) {
		set(json.getAsInt());
	}
}
