package dev.firefly.setting;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.function.Supplier;

/** A row of buttons. Nothing is saved. */
public final class ActionSetting extends Setting {
	public record Action(Supplier<String> label, Runnable run) {
		public Action(String label, Runnable run) {
			this(() -> label, run);
		}
	}

	private final List<Action> actions;

	public ActionSetting(String label, Action... actions) {
		super(null, label);
		this.actions = List.of(actions);
	}

	public List<Action> actions() {
		return actions;
	}

	@Override
	public JsonElement toJson() {
		return null;
	}

	@Override
	public void fromJson(JsonElement json) {
	}
}
