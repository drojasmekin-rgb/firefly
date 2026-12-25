package dev.firefly.setting;

import com.google.gson.JsonElement;

/** One adjustable value on a module. The menu draws a control for each subclass automatically. */
public abstract class Setting {
	private final String id;
	private final String label;

	protected Setting(String id, String label) {
		this.id = id;
		this.label = label;
	}

	/** Key used in the config file. Don't change it once players have configs. */
	public String id() {
		return id;
	}

	public String label() {
		return label;
	}

	public abstract JsonElement toJson();

	public abstract void fromJson(JsonElement json);
}
