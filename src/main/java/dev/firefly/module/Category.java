package dev.firefly.module;

/** Menu sections. A section only appears once a module uses it. */
public enum Category {
	VISUALS("Visuals"),
	QUALITY_OF_LIFE("Comfort"),
	WORLD("World"),
	MISC("Misc");

	private final String label;

	Category(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
