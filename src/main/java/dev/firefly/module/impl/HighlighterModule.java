package dev.firefly.module.impl;

import dev.firefly.module.Category;
import dev.firefly.module.Module;
import dev.firefly.module.WorldOverlay;
import dev.firefly.setting.BoolSetting;
import dev.firefly.setting.ColorSetting;
import dev.firefly.setting.EnumSetting;
import dev.firefly.setting.IntSetting;
import dev.firefly.util.ColorUtil;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.render.Frustum;
import net.minecraft.entity.Entity;
import net.minecraft.entity.PlayerLikeEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

/**
 * Highlights every loaded player entity, through walls.
 *
 * <p>The glow uses the game's own entity outline. The game skips an entity whose chunk section hasn't
 * been drawn yet (a cave you haven't looked into, say), so the box is drawn separately and covers those.
 */
public final class HighlighterModule extends Module implements WorldOverlay {
	/** How often the world is searched, in ticks. Positions still update every frame. */
	private static final int SCAN_INTERVAL = 4;
	private static final float SHIMMER_SECONDS = 4.0f;
	private static final float SHIMMER_HUE_RANGE = 0.055f;
	private static final float BOX_LINE_WIDTH = 2.0f;

	public enum Style {
		GLOW("Glow"),
		BOX("Box"),
		BOTH("Both");

		private final String label;

		Style(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	public enum Targets {
		EVERYONE("Everyone"),
		NPCS("NPCs only");

		private final String label;

		Targets(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	private record Target(Entity entity, double squaredDistance) {
	}

	public final ColorSetting color = setting(new ColorSetting("color", "Colour",
			0xFF5CD6,   // Orchid: almost nothing in a Minecraft world is this colour, so it stands out
			0xA98BFF,   // Lavender
			0x5CC8FF,   // Glacier
			0x4DFFC3,   // Mint
			0xF4FF5C,   // Citrus
			0xFF8A4D)); // Ember
	public final BoolSetting shimmer = setting(new BoolSetting("shimmer", "Shimmer", true));
	public final EnumSetting<Style> style = setting(new EnumSetting<>("style", "Style", Style.BOTH));
	public final EnumSetting<Targets> targets = setting(new EnumSetting<>("targets", "Highlight", Targets.EVERYONE));
	public final IntSetting boxFill = setting(new IntSetting("box_fill", "Box fill", 14, 0, 60, 2, "%"));
	public final IntSetting limit = setting(new IntSetting("limit", "Nearest shown", 500, 50, 3000, 50, ""));

	private List<Target> highlighted = List.of();
	private Set<Entity> highlightedSet = Set.of();
	private int loadedCount;
	private int ticksUntilScan;

	public HighlighterModule() {
		super("highlighter", "Highlighter", "Shows players and NPCs through walls", Category.VISUALS);
	}

	@Override
	protected void onEnable() {
		ticksUntilScan = 0;
	}

	@Override
	protected void onDisable() {
		clear();
	}

	@Override
	public void onTick(MinecraftClient client) {
		if (client.world == null || client.player == null) {
			clear();
			return;
		}
		if (--ticksUntilScan <= 0) {
			ticksUntilScan = SCAN_INTERVAL;
			scan(client);
		}
	}

	private void scan(MinecraftClient client) {
		List<Target> found = new ArrayList<>();
		for (Entity entity : client.world.getEntities()) {
			// PlayerLikeEntity covers normal players and the mannequins some NPC plugins use.
			if (!(entity instanceof PlayerLikeEntity) || entity == client.player) {
				continue;
			}
			if (targets.get() == Targets.NPCS && !isNpc(client, entity)) {
				continue;
			}
			found.add(new Target(entity, client.player.squaredDistanceTo(entity)));
		}

		loadedCount = found.size();
		found.sort(Comparator.comparingDouble(Target::squaredDistance));
		if (found.size() > limit.get()) {
			found = new ArrayList<>(found.subList(0, limit.get()));
		}

		Set<Entity> set = Collections.newSetFromMap(new IdentityHashMap<>());
		for (Target target : found) {
			set.add(target.entity());
		}
		highlighted = found;
		highlightedSet = set;
	}

	/**
	 * Real players show in the tab list; NPCs normally don't. Mannequins are never real players, and
	 * Citizens gives its NPCs version 2 UUIDs, which real accounts never have.
	 */
	private static boolean isNpc(MinecraftClient client, Entity entity) {
		if (!(entity instanceof PlayerEntity) || entity.getUuid().version() == 2) {
			return true;
		}
		ClientPlayNetworkHandler network = client.getNetworkHandler();
		if (network == null) {
			return false;
		}
		PlayerListEntry entry = network.getPlayerListEntry(entity.getUuid());
		return entry == null || !network.getListedPlayerListEntries().contains(entry);
	}

	private void clear() {
		highlighted = List.of();
		highlightedSet = Set.of();
		loadedCount = 0;
		ticksUntilScan = 0;
	}

	/** Outline colour for this entity as ARGB, or 0 to leave it alone. Called while entities are drawn. */
	public int glowColor(Entity entity) {
		if (!isEnabled() || style.get() == Style.BOX || !highlightedSet.contains(entity)) {
			return 0;
		}
		return ColorUtil.opaque(currentRgb(entity.getId()));
	}

	/** Draws the boxes. Called once per frame while the game is collecting world overlays. */
	@Override
	public void drawWorld(Frustum frustum, float tickProgress) {
		if (style.get() == Style.GLOW) {
			return;
		}
		float fill = boxFill.get() / 100.0f;
		for (Target target : highlighted) {
			Entity entity = target.entity();
			if (entity.isRemoved()) {
				continue;
			}
			Vec3d position = entity.getLerpedPos(tickProgress);
			Box box = entity.getBoundingBox()
					.offset(position.x - entity.getX(), position.y - entity.getY(), position.z - entity.getZ())
					.expand(0.06);
			if (!frustum.isVisible(box)) {
				continue;
			}
			int rgb = currentRgb(entity.getId());
			DrawStyle drawStyle = fill > 0.0f
					? DrawStyle.filledAndStroked(ColorUtil.opaque(rgb), BOX_LINE_WIDTH, ColorUtil.withAlpha(rgb, fill))
					: DrawStyle.stroked(ColorUtil.opaque(rgb), BOX_LINE_WIDTH);
			GizmoDrawing.box(box, drawStyle).ignoreOcclusion();
		}
	}

	/** The chosen colour, drifting gently in hue when shimmer is on. The seed keeps a crowd out of step. */
	public int currentRgb(int seed) {
		if (!shimmer.get()) {
			return color.rgb();
		}
		double seconds = System.nanoTime() / 1.0e9 % 3600.0;
		double phase = (seconds / SHIMMER_SECONDS + seed * 0.137) * Math.PI * 2.0;
		float hue = color.hue() + (float) Math.sin(phase) * SHIMMER_HUE_RANGE;
		return ColorUtil.hsvToRgb(hue, color.saturation(), color.value());
	}

	@Override
	public String status() {
		if (!isEnabled()) {
			return "Off";
		}
		if (loadedCount == 0) {
			return "None loaded nearby";
		}
		int nearest = (int) Math.round(Math.sqrt(highlighted.get(0).squaredDistance()));
		String count = String.format("%,d", loadedCount);
		if (loadedCount > highlighted.size()) {
			count = String.format("%,d of %,d", highlighted.size(), loadedCount);
		}
		return count + " found, nearest " + nearest + "m";
	}
}
