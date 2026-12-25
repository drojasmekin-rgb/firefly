package dev.firefly.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A choice between a few options. The enum's {@code toString()} is what the menu shows. */
public final class EnumSetting<E extends Enum<E>> extends Setting {
	private final E[] options;
	private E value;

	public EnumSetting(String id, String label, E defaultValue) {
		super(id, label);
		this.options = defaultValue.getDeclaringClass().getEnumConstants();
		this.value = defaultValue;
	}

	public E get() {
		return value;
	}

	public void set(E value) {
		this.value = value;
	}

	public int optionCount() {
		return options.length;
	}

	public String optionLabel(int index) {
		return options[index].toString();
	}

	public int selectedIndex() {
		return value.ordinal();
	}

	public void select(int index) {
		value = options[index];
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value.name());
	}

	@Override
	public void fromJson(JsonElement json) {
		String name = json.getAsString();
		for (E option : options) {
			if (option.name().equals(name)) {
				value = option;
			}
		}
	}
}
