package dev.firefly.setting;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** A list the player picks one entry from, such as imported files. Nothing is saved. */
public final class ListSetting extends Setting {
	private final Supplier<List<String>> items;
	private final IntSupplier selected;
	private final IntConsumer onSelect;

	/** The label shows in place of the list while it's empty. */
	public ListSetting(String emptyLabel, Supplier<List<String>> items, IntSupplier selected, IntConsumer onSelect) {
		super(null, emptyLabel);
		this.items = items;
		this.selected = selected;
		this.onSelect = onSelect;
	}

	public List<String> items() {
		return items.get();
	}

	public int selected() {
		return selected.getAsInt();
	}

	public void select(int index) {
		onSelect.accept(index);
	}

	@Override
	public JsonElement toJson() {
		return null;
	}

	@Override
	public void fromJson(JsonElement json) {
	}
}
