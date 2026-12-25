package dev.firefly.gui;

import dev.firefly.FireflyClient;
import dev.firefly.config.ConfigManager;
import dev.firefly.module.Category;
import dev.firefly.module.Module;
import dev.firefly.module.ModuleManager;
import dev.firefly.module.impl.HighlighterModule;
import dev.firefly.setting.ActionSetting;
import dev.firefly.setting.BoolSetting;
import dev.firefly.setting.ColorSetting;
import dev.firefly.setting.EnumSetting;
import dev.firefly.setting.IntSetting;
import dev.firefly.setting.ListSetting;
import dev.firefly.setting.Setting;
import dev.firefly.util.ColorUtil;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * The Right Alt menu: a list of modules, and a settings page for each one.
 *
 * <p>Everything is drawn straight from module data every frame. While drawing, each control also records
 * the area it covers in {@link #areas}, and mouse clicks are matched against that list.
 */
public final class FireflyScreen extends Screen {
	private static final int PANEL_WIDTH = 384;
	private static final int PANEL_HEIGHT = 252;
	private static final int SIDEBAR_WIDTH = 88;
	private static final int PADDING = 12;
	private static final int HEADER_HEIGHT = 40;
	private static final int CARD_HEIGHT = 38;
	private static final int CARD_GAP = 6;
	private static final int ROW_HEIGHT = 22;
	private static final int LIST_ROW_HEIGHT = 18;
	private static final int PICKER_HEIGHT = 68;
	private static final int SLIDER_WIDTH = 92;
	private static final int TOGGLE_WIDTH = 24;
	private static final int TOGGLE_HEIGHT = 12;
	private static final int MAX_SEARCH_LENGTH = 32;

	@FunctionalInterface
	private interface MouseAction {
		void at(double mouseX, double mouseY);
	}

	private record Area(int left, int top, int right, int bottom, MouseAction press, MouseAction rightPress,
			boolean drags) {
		boolean contains(double x, double y) {
			return x >= left && x < right && y >= top && y < bottom;
		}
	}

	private final List<Area> areas = new ArrayList<>();
	private final Map<Object, Float> animations = new IdentityHashMap<>();

	private Category selectedCategory;
	private Module openModule;
	private String search = "";
	private boolean searchFocused;
	private int scroll;
	private int maxScroll;
	private MouseAction dragging;

	private long openedAt;
	private long lastFrame;
	private float frameSeconds;

	private int panelX;
	private int panelY;
	private int panelWidth;
	private int panelHeight;
	private int mouseX;
	private int mouseY;
	/** Controls only react inside this vertical range, so scrolled-away rows can't be clicked. */
	private int clipTop;
	private int clipBottom;

	public FireflyScreen() {
		super(Text.literal("Firefly"));
	}

	@Override
	protected void init() {
		panelWidth = Math.min(PANEL_WIDTH, width - 12);
		panelHeight = Math.min(PANEL_HEIGHT, height - 12);
		panelX = (width - panelWidth) / 2;
		panelY = (height - panelHeight) / 2;
		if (openedAt == 0L) {
			openedAt = System.nanoTime();
			lastFrame = openedAt;
		}
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void removed() {
		ConfigManager.save();
	}

	/** A light dim instead of the usual blur, so highlight changes are visible behind the menu. */
	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
		context.fill(0, 0, width, height, Theme.BACKDROP);
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
		long now = System.nanoTime();
		frameSeconds = Math.min(0.1f, (now - lastFrame) / 1.0e9f);
		lastFrame = now;
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		areas.clear();
		clipTop = 0;
		clipBottom = height;

		// Slides up a few pixels when opened.
		float opened = ColorUtil.clamp01((now - openedAt) / 1.6e8f);
		float slide = (1.0f - opened) * (1.0f - opened) * 10.0f;
		context.getMatrices().pushMatrix();
		context.getMatrices().translate(0.0f, slide);

		Draw.roundRect(context, panelX - 1, panelY - 1, panelWidth + 2, panelHeight + 2, 9, Theme.BORDER);
		Draw.roundRect(context, panelX, panelY, panelWidth, panelHeight, 8, Theme.PANEL);
		drawSidebar(context);
		if (openModule == null) {
			drawModuleList(context);
		} else {
			drawSettings(context, openModule);
		}

		context.getMatrices().popMatrix();
	}

	// ---- Sidebar ----

	private void drawSidebar(DrawContext context) {
		Draw.roundRect(context, panelX, panelY, SIDEBAR_WIDTH, panelHeight, 8, Theme.SIDEBAR);
		context.fill(panelX + SIDEBAR_WIDTH - 8, panelY, panelX + SIDEBAR_WIDTH, panelY + panelHeight, Theme.SIDEBAR);

		int logoX = panelX + 17;
		int logoY = panelY + 20;
		Draw.circle(context, logoX, logoY, 6, ColorUtil.withAlpha(Theme.ACCENT, 0.22f));
		Draw.circle(context, logoX, logoY, 3, Theme.ACCENT);
		Draw.text(context, textRenderer, "Firefly", logoX + 11, logoY - 4, Theme.TEXT);

		int y = panelY + HEADER_HEIGHT;
		drawCategory(context, null, "All", y);
		for (Category category : Category.values()) {
			if (countIn(category) > 0) {
				y += 20;
				drawCategory(context, category, category.label(), y);
			}
		}
	}

	private void drawCategory(DrawContext context, Category category, String label, int y) {
		int x = panelX + 7;
		int w = SIDEBAR_WIDTH - 14;
		boolean selected = category == selectedCategory;
		boolean hovered = hovering(x, y, w, 17);
		if (selected || hovered) {
			Draw.roundRect(context, x, y, w, 17, 5, selected ? Theme.CONTROL : Theme.CARD);
		}
		Draw.text(context, textRenderer, label, x + 8, y + 5, selected ? Theme.TEXT : Theme.TEXT_DIM);
		String count = String.valueOf(countIn(category));
		Draw.text(context, textRenderer, count, x + w - 7 - textRenderer.getWidth(count), y + 5, Theme.TEXT_DIM);
		button(x, y, w, 17, (mx, my) -> {
			selectedCategory = category;
			showList();
		});
	}

	private static int countIn(Category category) {
		int count = 0;
		for (Module module : ModuleManager.all()) {
			if (category == null || module.category() == category) {
				count++;
			}
		}
		return count;
	}

	// ---- Module list ----

	private void drawModuleList(DrawContext context) {
		int x = contentX();
		int w = contentWidth();
		String title = selectedCategory == null ? "All modules" : selectedCategory.label();
		Draw.text(context, textRenderer, title, x, panelY + 16, Theme.TEXT);
		drawSearch(context, x + w - 112, panelY + 11, 112, 18);

		List<Module> visible = visibleModules();
		beginScroll(context, visible.size() * (CARD_HEIGHT + CARD_GAP) - CARD_GAP);
		int y = panelY + HEADER_HEIGHT - scroll;
		for (Module module : visible) {
			drawCard(context, module, x, y, w);
			y += CARD_HEIGHT + CARD_GAP;
		}
		if (visible.isEmpty()) {
			Draw.text(context, textRenderer, Draw.fit(textRenderer, "No modules match \"" + search + "\"", w),
					x, y + 8, Theme.TEXT_DIM);
		}
		endScroll(context);
	}

	private List<Module> visibleModules() {
		String query = search.strip().toLowerCase(Locale.ROOT);
		List<Module> visible = new ArrayList<>();
		for (Module module : ModuleManager.all()) {
			boolean inCategory = selectedCategory == null || module.category() == selectedCategory;
			boolean matches = module.name().toLowerCase(Locale.ROOT).contains(query)
					|| module.description().toLowerCase(Locale.ROOT).contains(query);
			if (inCategory && matches) {
				visible.add(module);
			}
		}
		return visible;
	}

	private void drawSearch(DrawContext context, int x, int y, int w, int h) {
		Draw.roundRect(context, x, y, w, h, 6, searchFocused ? Theme.ACCENT : Theme.CONTROL);
		Draw.roundRect(context, x + 1, y + 1, w - 2, h - 2, 5, Theme.SIDEBAR);
		int textWidth = w - 16;
		if (search.isEmpty() && !searchFocused) {
			Draw.text(context, textRenderer, "Search", x + 8, y + 5, Theme.TEXT_DIM);
		} else {
			// Keep the end of long text in view, where the cursor is.
			String shown = search;
			while (textRenderer.getWidth(shown) > textWidth) {
				shown = shown.substring(1);
			}
			Draw.text(context, textRenderer, shown, x + 8, y + 5, Theme.TEXT);
			if (searchFocused && System.nanoTime() / 500_000_000L % 2L == 0L) {
				int cursor = x + 8 + textRenderer.getWidth(shown);
				context.fill(cursor, y + 4, cursor + 1, y + 14, Theme.ACCENT);
			}
		}
		button(x, y, w, h, (mx, my) -> searchFocused = true);
	}

	private void drawCard(DrawContext context, Module module, int x, int y, int w) {
		boolean hovered = hovering(x, y, w, CARD_HEIGHT);
		float on = animate(module, module.isEnabled());
		Draw.roundRect(context, x, y, w, CARD_HEIGHT, 7, hovered ? Theme.CARD_HOVER : Theme.CARD);

		boolean hasSettings = !module.settings().isEmpty();
		int toggleX = x + w - 10 - TOGGLE_WIDTH;
		int gearX = toggleX - 24;
		int textWidth = (hasSettings ? gearX : toggleX) - x - 18;
		Draw.text(context, textRenderer, module.name(), x + 11, y + 9, Theme.TEXT);
		Draw.text(context, textRenderer, Draw.fit(textRenderer, module.description(), textWidth),
				x + 11, y + 21, Theme.TEXT_DIM);
		drawToggle(context, toggleX, y + (CARD_HEIGHT - TOGGLE_HEIGHT) / 2, on);

		// Later areas win, so the settings button sits on top of the card.
		area(x, y, w, CARD_HEIGHT, (mx, my) -> toggle(module), hasSettings ? (mx, my) -> openSettings(module) : null, false);
		if (hasSettings) {
			int gearY = y + (CARD_HEIGHT - 18) / 2;
			boolean gearHovered = hovering(gearX, gearY, 18, 18);
			if (gearHovered) {
				Draw.roundRect(context, gearX, gearY, 18, 18, 5, Theme.CONTROL_HOVER);
			}
			drawSettingsIcon(context, gearX + 4, gearY + 4, gearHovered ? Theme.TEXT : Theme.TEXT_DIM);
			button(gearX, gearY, 18, 18, (mx, my) -> openSettings(module));
		}
	}

	/** Two little sliders, 10 by 10. */
	private static void drawSettingsIcon(DrawContext context, int x, int y, int color) {
		context.fill(x, y + 2, x + 10, y + 3, color);
		context.fill(x + 6, y, x + 8, y + 5, color);
		context.fill(x, y + 7, x + 10, y + 8, color);
		context.fill(x + 2, y + 5, x + 4, y + 10, color);
	}

	// ---- Settings page ----

	private void drawSettings(DrawContext context, Module module) {
		int x = contentX();
		int w = contentWidth();

		boolean backHovered = hovering(x - 4, panelY + 11, 18, 18);
		Draw.roundRect(context, x - 4, panelY + 11, 18, 18, 5, backHovered ? Theme.CONTROL_HOVER : Theme.CONTROL);
		for (int i = 0; i < 4; i++) {
			context.fill(x + 3 + i, panelY + 19 - i, x + 5 + i, panelY + 20 - i, Theme.TEXT);
			context.fill(x + 3 + i, panelY + 20 + i, x + 5 + i, panelY + 21 + i, Theme.TEXT);
		}
		button(x - 4, panelY + 11, 18, 18, (mx, my) -> showList());

		int toggleX = x + w - TOGGLE_WIDTH;
		Draw.text(context, textRenderer, module.name(), x + 21, panelY + 11, Theme.TEXT);
		Draw.text(context, textRenderer, Draw.fit(textRenderer, module.status(), toggleX - x - 27),
				x + 21, panelY + 22, Theme.TEXT_DIM);
		drawToggle(context, toggleX, panelY + 14, animate(module, module.isEnabled()));
		button(toggleX - 4, panelY + 10, TOGGLE_WIDTH + 8, 20, (mx, my) -> toggle(module));

		int contentHeight = 0;
		for (Setting setting : module.settings()) {
			contentHeight += settingHeight(setting);
		}
		beginScroll(context, contentHeight);
		int y = panelY + HEADER_HEIGHT - scroll;
		for (Setting setting : module.settings()) {
			drawSetting(context, module, setting, x, y, w);
			y += settingHeight(setting);
		}
		endScroll(context);
	}

	private static int settingHeight(Setting setting) {
		if (setting instanceof ColorSetting) {
			return PICKER_HEIGHT + 26;
		}
		if (setting instanceof ListSetting list) {
			return Math.max(1, list.items().size()) * LIST_ROW_HEIGHT + 8;
		}
		return ROW_HEIGHT;
	}

	private void drawSetting(DrawContext context, Module module, Setting setting, int x, int y, int w) {
		if (setting instanceof ColorSetting color) {
			drawColorPicker(context, module, color, x, y, w);
			return;
		}
		if (setting instanceof ListSetting list) {
			drawList(context, list, x, y, w);
			return;
		}
		Draw.text(context, textRenderer, setting.label(), x, y + 7, Theme.TEXT);
		if (setting instanceof BoolSetting bool) {
			int toggleX = x + w - TOGGLE_WIDTH;
			drawToggle(context, toggleX, y + 5, animate(bool, bool.get()));
			button(x, y, w, ROW_HEIGHT, (mx, my) -> bool.set(!bool.get()));
		} else if (setting instanceof IntSetting number) {
			drawSlider(context, number, x + w - SLIDER_WIDTH, y + 5);
		} else if (setting instanceof EnumSetting<?> choice) {
			drawChoice(context, choice, x + w, y + 2);
		} else if (setting instanceof ActionSetting actions) {
			drawActions(context, actions, x + w, y + 2);
		}
	}

	private void drawSlider(DrawContext context, IntSetting setting, int x, int y) {
		String value = setting.display();
		Draw.text(context, textRenderer, value, x - 8 - textRenderer.getWidth(value), y + 2, Theme.TEXT_DIM);
		int knobX = x + 5 + Math.round(setting.fraction() * (SLIDER_WIDTH - 10));
		Draw.roundRect(context, x, y + 4, SLIDER_WIDTH, 4, 2, Theme.CONTROL);
		Draw.roundRect(context, x, y + 4, knobX - x, 4, 2, Theme.ACCENT);
		Draw.circle(context, knobX, y + 6, 5, Theme.KNOB);
		area(x - 4, y - 3, SLIDER_WIDTH + 8, 18,
				(mx, my) -> setting.setFraction(ColorUtil.clamp01((float) (mx - x - 5) / (SLIDER_WIDTH - 10))), null, true);
	}

	private void drawChoice(DrawContext context, EnumSetting<?> setting, int right, int y) {
		int total = 4;
		for (int i = 0; i < setting.optionCount(); i++) {
			total += textRenderer.getWidth(setting.optionLabel(i)) + 14;
		}
		int x = right - total;
		Draw.roundRect(context, x, y, total, 18, 6, Theme.SIDEBAR);
		x += 2;
		for (int i = 0; i < setting.optionCount(); i++) {
			String label = setting.optionLabel(i);
			int w = textRenderer.getWidth(label) + 14;
			boolean selected = i == setting.selectedIndex();
			if (selected) {
				Draw.roundRect(context, x, y + 2, w, 14, 5, Theme.ACCENT);
			}
			int color = selected ? Theme.ON_ACCENT : hovering(x, y, w, 18) ? Theme.TEXT : Theme.TEXT_DIM;
			Draw.text(context, textRenderer, label, x + 7, y + 5, color);
			int index = i;
			button(x, y, w, 18, (mx, my) -> setting.select(index));
			x += w;
		}
	}

	private void drawActions(DrawContext context, ActionSetting setting, int right, int y) {
		int x = right;
		for (int i = setting.actions().size() - 1; i >= 0; i--) {
			ActionSetting.Action action = setting.actions().get(i);
			String label = action.label().get();
			int w = textRenderer.getWidth(label) + 14;
			x -= w;
			boolean hovered = hovering(x, y, w, 17);
			Draw.roundRect(context, x, y, w, 17, 5, hovered ? Theme.CONTROL_HOVER : Theme.CONTROL);
			Draw.text(context, textRenderer, label, x + 7, y + 5, Theme.TEXT);
			button(x, y, w, 17, (mx, my) -> action.run().run());
			x -= 4;
		}
	}

	private void drawList(DrawContext context, ListSetting setting, int x, int y, int w) {
		List<String> items = setting.items();
		int height = Math.max(1, items.size()) * LIST_ROW_HEIGHT + 2;
		Draw.roundRect(context, x, y + 1, w, height, 6, Theme.SIDEBAR);
		if (items.isEmpty()) {
			Draw.text(context, textRenderer, Draw.fit(textRenderer, setting.label(), w - 16), x + 8, y + 7, Theme.TEXT_DIM);
			return;
		}
		int rowY = y + 2;
		for (int i = 0; i < items.size(); i++) {
			boolean selected = i == setting.selected();
			boolean hovered = hovering(x, rowY, w, LIST_ROW_HEIGHT);
			if (selected || hovered) {
				Draw.roundRect(context, x + 2, rowY + 1, w - 4, LIST_ROW_HEIGHT - 2, 5, selected ? Theme.ACCENT : Theme.CARD);
			}
			Draw.text(context, textRenderer, Draw.fit(textRenderer, items.get(i), w - 16), x + 8, rowY + 5,
					selected ? Theme.ON_ACCENT : Theme.TEXT);
			int index = i;
			button(x, rowY, w, LIST_ROW_HEIGHT, (mx, my) -> setting.select(index));
			rowY += LIST_ROW_HEIGHT;
		}
	}

	private void drawColorPicker(DrawContext context, Module module, ColorSetting color, int x, int y, int w) {
		int half = (w - 12) / 2;

		// Saturation runs left to right, brightness bottom to top.
		int pure = ColorUtil.opaque(ColorUtil.hsvToRgb(color.hue(), 1.0f, 1.0f));
		Draw.horizontalGradient(context, x, y, half, PICKER_HEIGHT, 0xFFFFFFFF, pure);
		context.fillGradient(x, y, x + half, y + PICKER_HEIGHT, 0x00000000, 0xFF000000);
		area(x, y, half, PICKER_HEIGHT, (mx, my) -> color.setSaturationAndValue(
				(float) (mx - x) / (half - 1), 1.0f - (float) (my - y) / (PICKER_HEIGHT - 1)), null, true);
		int dotX = x + Math.round(color.saturation() * (half - 1));
		int dotY = y + Math.round((1.0f - color.value()) * (PICKER_HEIGHT - 1));
		dotX = Math.max(x + 4, Math.min(x + half - 4, dotX));
		dotY = Math.max(y + 4, Math.min(y + PICKER_HEIGHT - 4, dotY));
		Draw.circle(context, dotX, dotY, 4, Theme.KNOB);
		Draw.circle(context, dotX, dotY, 3, ColorUtil.opaque(color.rgb()));

		int hueY = y + PICKER_HEIGHT + 8;
		Draw.hueBar(context, x, hueY, half, 8);
		int hueX = x + Math.round(color.hue() * (half - 1));
		hueX = Math.max(x + 5, Math.min(x + half - 5, hueX));
		Draw.circle(context, hueX, hueY + 4, 5, Theme.KNOB);
		Draw.circle(context, hueX, hueY + 4, 3, pure);
		area(x - 2, hueY - 4, half + 4, 16, (mx, my) -> color.setHue((float) (mx - x) / (half - 1)), null, true);

		int rightX = x + half + 12;
		int rightWidth = w - half - 12;
		if (module instanceof HighlighterModule highlighter) {
			Preview.draw(context, highlighter, rightX, y, rightWidth, PICKER_HEIGHT);
		} else {
			Draw.roundRect(context, rightX, y, rightWidth, PICKER_HEIGHT, 6, ColorUtil.opaque(color.rgb()));
		}

		int[] swatches = color.swatches();
		for (int i = 0; i < swatches.length; i++) {
			int rgb = swatches[i];
			int centerX = rightX + 6 + (swatches.length == 1 ? 0 : i * (rightWidth - 12) / (swatches.length - 1));
			int centerY = hueY + 4;
			if (color.rgb() == rgb) {
				Draw.circle(context, centerX, centerY, 7, Theme.TEXT);
				Draw.circle(context, centerX, centerY, 6, Theme.PANEL);
			}
			boolean hovered = hovering(centerX - 7, centerY - 7, 14, 14);
			Draw.circle(context, centerX, centerY, 5, hovered ? ColorUtil.mix(ColorUtil.opaque(rgb), 0xFFFFFFFF, 0.3f) : ColorUtil.opaque(rgb));
			button(centerX - 7, centerY - 7, 14, 14, (mx, my) -> color.setRgb(rgb));
		}
	}

	// ---- Shared controls ----

	private static void drawToggle(DrawContext context, int x, int y, float on) {
		Draw.roundRect(context, x, y, TOGGLE_WIDTH, TOGGLE_HEIGHT, 6, ColorUtil.mix(Theme.CONTROL, Theme.ACCENT, on));
		int knobX = x + 6 + Math.round(on * (TOGGLE_WIDTH - 12));
		Draw.circle(context, knobX, y + 6, 4, Theme.KNOB);
	}

	/** Eases between 0 and 1 as something switches on or off. */
	private float animate(Object key, boolean on) {
		float goal = on ? 1.0f : 0.0f;
		float current = animations.getOrDefault(key, goal);
		float step = frameSeconds * 8.0f;
		current = current < goal ? Math.min(goal, current + step) : Math.max(goal, current - step);
		animations.put(key, current);
		return current * current * (3.0f - 2.0f * current);
	}

	private void beginScroll(DrawContext context, int contentHeight) {
		clipTop = panelY + HEADER_HEIGHT;
		clipBottom = panelY + panelHeight - 8;
		maxScroll = Math.max(0, contentHeight - (clipBottom - clipTop));
		scroll = Math.max(0, Math.min(maxScroll, scroll));
		context.enableScissor(panelX + SIDEBAR_WIDTH, clipTop, panelX + panelWidth, clipBottom);
	}

	private void endScroll(DrawContext context) {
		context.disableScissor();
		if (maxScroll > 0) {
			int track = clipBottom - clipTop;
			int thumb = Math.max(16, track * track / (track + maxScroll));
			int thumbY = clipTop + (track - thumb) * scroll / maxScroll;
			Draw.roundRect(context, panelX + panelWidth - 6, thumbY, 2, thumb, 1, Theme.CONTROL_HOVER);
		}
	}

	private int contentX() {
		return panelX + SIDEBAR_WIDTH + PADDING;
	}

	private int contentWidth() {
		return panelWidth - SIDEBAR_WIDTH - PADDING * 2;
	}

	private boolean hovering(int x, int y, int w, int h) {
		return dragging == null && mouseX >= x && mouseX < x + w
				&& mouseY >= Math.max(y, clipTop) && mouseY < Math.min(y + h, clipBottom);
	}

	private void button(int x, int y, int w, int h, MouseAction press) {
		area(x, y, w, h, press, null, false);
	}

	private void area(int x, int y, int w, int h, MouseAction press, MouseAction rightPress, boolean drags) {
		int top = Math.max(y, clipTop);
		int bottom = Math.min(y + h, clipBottom);
		if (bottom > top) {
			areas.add(new Area(x, top, x + w, bottom, press, rightPress, drags));
		}
	}

	// ---- Actions and input ----

	private void toggle(Module module) {
		module.setEnabled(!module.isEnabled());
		ConfigManager.save();
	}

	private void openSettings(Module module) {
		openModule = module;
		searchFocused = false;
		scroll = 0;
	}

	private void showList() {
		openModule = null;
		scroll = 0;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		searchFocused = false;
		boolean right = click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
		if (!right && click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			return super.mouseClicked(click, doubled);
		}
		for (int i = areas.size() - 1; i >= 0; i--) {
			Area area = areas.get(i);
			if (!area.contains(click.x(), click.y())) {
				continue;
			}
			MouseAction action = right ? area.rightPress() : area.press();
			if (action == null) {
				return true;
			}
			action.at(click.x(), click.y());
			if (area.drags()) {
				dragging = action;
			}
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double offsetX, double offsetY) {
		if (dragging != null) {
			dragging.at(click.x(), click.y());
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (dragging != null) {
			dragging = null;
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (maxScroll == 0 || dragging != null) {
			return false;
		}
		scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(verticalAmount * 18.0)));
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (searchFocused) {
			if (input.key() == GLFW.GLFW_KEY_BACKSPACE) {
				if (!search.isEmpty()) {
					search = search.substring(0, search.offsetByCodePoints(search.length(), -1));
				}
				return true;
			}
			if (input.key() == GLFW.GLFW_KEY_ESCAPE || input.key() == GLFW.GLFW_KEY_ENTER) {
				searchFocused = false;
				return true;
			}
		}
		if (FireflyClient.openGuiKey().matchesKey(input)) {
			close();
			return true;
		}
		if (input.key() == GLFW.GLFW_KEY_ESCAPE && openModule != null) {
			showList();
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public void onFilesDropped(List<Path> paths) {
		if (openModule == null || !openModule.onFilesDropped(paths)) {
			super.onFilesDropped(paths);
		}
	}

	@Override
	public boolean charTyped(CharInput input) {
		if (searchFocused && input.isValidChar() && search.length() < MAX_SEARCH_LENGTH) {
			search += input.asString();
			scroll = 0;
			return true;
		}
		return super.charTyped(input);
	}
}
