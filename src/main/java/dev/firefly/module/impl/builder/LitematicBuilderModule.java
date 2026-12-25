package dev.firefly.module.impl.builder;

import dev.firefly.FireflyClient;
import dev.firefly.module.Category;
import dev.firefly.module.Module;
import dev.firefly.module.WorldOverlay;
import dev.firefly.setting.ActionSetting;
import dev.firefly.setting.ActionSetting.Action;
import dev.firefly.setting.ColorSetting;
import dev.firefly.setting.EnumSetting;
import dev.firefly.setting.IntSetting;
import dev.firefly.setting.ListSetting;
import dev.firefly.util.ColorUtil;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.command.permission.Permission;
import net.minecraft.command.permission.PermissionLevel;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Hand;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

/**
 * Builds a .litematic from the player's inventory, and mines whatever is in the way.
 *
 * <p>It only works in singleplayer or where the player is an operator. It makes no attempt to look like
 * manual building: on a server with an anti-cheat, exempt your own account instead.
 */
public final class LitematicBuilderModule extends Module implements WorldOverlay {
	private static final double MAX_REACH = 4.5;
	private static final int GHOST_RADIUS = 20;
	private static final int MAX_GHOSTS = 1200;
	private static final int CELLS_PER_TICK = 30_000;
	private static final int PLANS_PER_TICK = 40;
	private static final int RETRY_TICKS = 15;
	private static final int MINING_TIMEOUT_TICKS = 600;
	private static final float PULSE_SECONDS = 0.45f;
	private static final int WRONG_COLOR = 0xFF5A5A;

	public enum Mining {
		OFF("Off"),
		NEEDED("Needed"),
		WHOLE_AREA("Whole area");

		private final String label;

		Mining(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	private record Ghost(Box box, int rgb, boolean wrong, double squaredDistance) {
	}

	private record Pulse(Box box, long startedAt) {
	}

	/** Totals from one full pass over the schematic. */
	private static final class Survey {
		private int next;
		private int total;
		private int done;
		private BlockPos nearest;
		private double nearestDistance = Double.MAX_VALUE;
		private final Map<Item, Integer> remaining = new HashMap<>();
	}

	public final EnumSetting<Mining> mining;
	public final IntSetting speed;
	public final IntSetting ghostFill;
	public final ColorSetting color;

	private List<String> files = List.of();
	private boolean loading;
	private String message;

	private Schematic schematic;
	private Placement placement;
	private ClientWorld placedIn;
	private boolean building;

	private Survey survey = new Survey();
	private Survey lastSurvey;
	private List<Ghost> ghosts = List.of();
	private final List<Pulse> pulses = new ArrayList<>();
	private final Map<BlockPos, Integer> retryAt = new HashMap<>();
	private int ticks;
	private float placeBudget;
	private PlacementPlanner.Plan turningFor;
	private float yawBefore;
	private float pitchBefore;
	private BlockPos miningPos;
	private int miningTicks;
	private Item missingItem;
	private boolean containerInTheWay;
	private int lastActionTick;

	public LitematicBuilderModule() {
		super("litematic_builder", "Litematic Builder", "Builds schematics from your inventory", Category.WORLD);
		setting(new ActionSetting("Schematics", new Action("Import .litematic", this::chooseFile)));
		setting(new ListSetting("Import one, or drop a file here", () -> files, this::selectedFile, this::select));
		setting(new ActionSetting("Position", new Action("Place here", this::placeHere), new Action("Rotate", this::rotate)));
		setting(new ActionSetting("Move",
				new Action("X-", () -> move(-1, 0, 0)), new Action("X+", () -> move(1, 0, 0)),
				new Action("Y-", () -> move(0, -1, 0)), new Action("Y+", () -> move(0, 1, 0)),
				new Action("Z-", () -> move(0, 0, -1)), new Action("Z+", () -> move(0, 0, 1))));
		setting(new ActionSetting("Build", new Action("List materials", this::printMaterials),
				new Action(() -> building ? "Pause" : "Start building", this::toggleBuilding)));
		mining = setting(new EnumSetting<>("mining", "Mining", Mining.NEEDED));
		speed = setting(new IntSetting("speed", "Blocks per second", 8, 1, 20, 1, ""));
		ghostFill = setting(new IntSetting("ghost_fill", "Ghost opacity", 30, 0, 80, 5, "%"));
		color = setting(new ColorSetting("color", "Outline colour",
				0x5CC8FF, 0x4DFFC3, 0xA98BFF, 0xFF5CD6, 0xF4FF5C, 0xFF8A4D));
	}

	// ---- Files ----

	/** Re-reads the list of imported files. */
	public void refreshFiles() {
		files = SchematicFiles.list();
	}

	private int selectedFile() {
		return schematic == null ? -1 : files.indexOf(schematic.name());
	}

	private void chooseFile() {
		if (loading) {
			return;
		}
		// The picker blocks until it's closed. macOS only allows it on the main thread.
		if (Util.getOperatingSystem() == Util.OperatingSystem.OSX) {
			Path file = SchematicFiles.choose();
			if (file != null) {
				importFile(file);
			}
			return;
		}
		loading = true;
		CompletableFuture.supplyAsync(SchematicFiles::choose, Util.getIoWorkerExecutor()).whenCompleteAsync((file, error) -> {
			loading = false;
			if (error != null) {
				FireflyClient.LOGGER.error("Couldn't open the file picker", error);
				message = "Couldn't open the picker, drop the file here";
			} else if (file != null) {
				importFile(file);
			}
		}, MinecraftClient.getInstance());
	}

	public void importFile(Path file) {
		load(() -> SchematicFiles.importFile(file));
	}

	private void select(int index) {
		String name = files.get(index);
		load(() -> LitematicReader.read(SchematicFiles.path(name), name));
	}

	@FunctionalInterface
	private interface Loader {
		Schematic load() throws IOException;
	}

	private void load(Loader loader) {
		if (loading) {
			return;
		}
		loading = true;
		CompletableFuture.supplyAsync(() -> {
			try {
				return loader.load();
			} catch (IOException e) {
				throw new CompletionException(e);
			}
		}, Util.getIoWorkerExecutor()).whenCompleteAsync((loaded, error) -> {
			loading = false;
			refreshFiles();
			if (error != null) {
				Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
				FireflyClient.LOGGER.warn("Couldn't load schematic", cause);
				message = cause instanceof IOException && cause.getMessage() != null ? cause.getMessage() : "Couldn't read that file";
				return;
			}
			clearPlacement();
			schematic = loaded;
			setEnabled(true);
			message = loaded.unknownBlocks() > 0
					? loaded.unknownBlocks() + " blocks aren't in 1.21.11, skipped"
					: null;
		}, MinecraftClient.getInstance());
	}

	@Override
	public boolean onFilesDropped(List<Path> dropped) {
		for (Path file : dropped) {
			if (SchematicFiles.isLitematic(file.getFileName().toString())) {
				importFile(file);
				return true;
			}
		}
		return false;
	}

	// ---- Positioning ----

	private void placeHere() {
		ClientPlayerEntity player = MinecraftClient.getInstance().player;
		if (player != null) {
			place(player.getBlockPos(), placement == null ? BlockRotation.NONE : placement.rotation);
		}
	}

	/** Puts the selected schematic's lowest north-west corner at a position. */
	public void place(BlockPos origin, BlockRotation rotation) {
		if (schematic == null) {
			message = "Import or pick a schematic first";
			return;
		}
		setEnabled(true);
		stopWorking();
		placement = new Placement(schematic, origin, rotation);
		placedIn = MinecraftClient.getInstance().world;
		building = false;
		message = null;
		resetSurvey();
	}

	private void rotate() {
		if (placement != null) {
			place(placement.origin, placement.rotation.rotate(BlockRotation.CLOCKWISE_90));
		}
	}

	private void move(int x, int y, int z) {
		if (placement != null) {
			place(placement.origin.add(x, y, z), placement.rotation);
		}
	}

	private void resetSurvey() {
		survey = new Survey();
		lastSurvey = null;
		ghosts = List.of();
		retryAt.clear();
		ticks = 0;
		lastActionTick = 0;
	}

	private void clearPlacement() {
		stopWorking();
		placement = null;
		placedIn = null;
		building = false;
		resetSurvey();
	}

	// ---- Building ----

	private void toggleBuilding() {
		if (building) {
			pause();
		} else if (start()) {
			MinecraftClient.getInstance().setScreen(null);
		}
	}

	/** Starts building. Returns false, with the reason in the status text, if it can't. */
	public boolean start() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (placement == null) {
			message = schematic == null ? "Import or pick a schematic first" : "Press Place here first";
			return false;
		}
		if (!isAllowed(client)) {
			message = "You need to be an operator on this server";
			return false;
		}
		setEnabled(true);
		building = true;
		message = null;
		lastActionTick = ticks;
		return true;
	}

	public void pause() {
		building = false;
		stopWorking();
	}

	private static boolean isAllowed(MinecraftClient client) {
		return client.isInSingleplayer() || client.player != null
				&& client.player.getPermissions().hasPermission(new Permission.Level(PermissionLevel.fromLevel(2)));
	}

	@Override
	protected void onDisable() {
		pause();
		ghosts = List.of();
		pulses.clear();
	}

	public boolean isMining() {
		return miningPos != null;
	}

	/** Lets go of anything half done. */
	private void stopWorking() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (turningFor != null) {
			finishTurn(client.player);
		}
		if (miningPos != null) {
			miningPos = null;
			if (client.interactionManager != null && client.player != null) {
				client.interactionManager.cancelBlockBreaking();
			}
		}
	}

	@Override
	public void onTick(MinecraftClient client) {
		if (placement == null) {
			return;
		}
		if (client.world == null || client.player == null || client.world != placedIn) {
			// Different world or dimension: the old position means nothing here.
			miningPos = null;
			turningFor = null;
			clearPlacement();
			return;
		}
		ticks++;
		updateSurvey(client);
		if (ticks % 10 == 1) {
			updateGhosts(client);
			retryAt.values().removeIf(tick -> tick <= ticks);
		}
		if (!building) {
			return;
		}
		if (!isAllowed(client)) {
			pause();
			message = "You need to be an operator on this server";
			return;
		}
		if (client.currentScreen != null || client.player.currentScreenHandler != client.player.playerScreenHandler
				|| client.player.isSpectator() || !client.player.isAlive()) {
			stopWorking();
			return;
		}
		work(client);
	}

	private void work(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (turningFor != null) {
			// The look change went out with this tick's movement, so the server now agrees which way we face.
			PlacementPlanner.Plan plan = turningFor;
			click(client, plan);
			finishTurn(player);
			return;
		}
		if (miningPos != null) {
			if (!keepMining(client)) {
				miningPos = null;
				client.interactionManager.cancelBlockBreaking();
			}
			return;
		}

		placeBudget = Math.min(1.0f, placeBudget + speed.get() / 20.0f);
		if (placeBudget < 1.0f) {
			return;
		}

		double reach = Math.min(MAX_REACH, player.getBlockInteractionRange());
		List<BlockPos> nearby = cellsInReach(player, reach);
		missingItem = null;
		containerInTheWay = false;
		BlockPos toMine = null;
		int plans = 0;
		for (BlockPos pos : nearby) {
			BlockState wanted = placement.target(pos);
			BlockState actual = client.world.getBlockState(pos);
			boolean buildable = BlockMatch.isBuildable(wanted);
			if (!buildable) {
				if (wanted.isAir() && mining.get() == Mining.WHOLE_AREA && canMine(client, pos, actual)) {
					toMine = pos;
				}
				continue;
			}
			if (BlockMatch.matches(wanted, actual)) {
				continue;
			}
			boolean halfSlab = BlockMatch.isDoubleSlab(wanted) && actual.getBlock() == wanted.getBlock();
			if (!actual.isReplaceable() && !halfSlab) {
				if (mining.get() != Mining.OFF && canMine(client, pos, actual)) {
					toMine = pos;
				}
				continue;
			}
			if (BlockMatch.isSecondHalf(wanted) || plans >= PLANS_PER_TICK || retryAt.containsKey(pos)) {
				continue;
			}
			int slot = findItem(player, BlockMatch.item(wanted));
			if (slot < 0) {
				missingItem = BlockMatch.item(wanted);
				continue;
			}
			plans++;
			ItemStack stack = player.getInventory().getStack(slot);
			PlacementPlanner.Plan plan = PlacementPlanner.plan(player, client.world, pos, wanted, stack, reach);
			if (plan == null) {
				retryAt.put(pos, ticks + RETRY_TICKS);
				continue;
			}
			hold(client, slot);
			placeBudget -= 1.0f;
			lastActionTick = ticks;
			if (plan.turns()) {
				yawBefore = player.getYaw();
				pitchBefore = player.getPitch();
				player.setYaw(plan.yaw());
				player.setPitch(plan.pitch());
				turningFor = plan;
			} else {
				click(client, plan);
			}
			return;
		}

		// Cells run bottom to top, so this is the highest one and nothing gets undermined.
		if (toMine != null) {
			miningPos = toMine;
			miningTicks = 0;
			lastActionTick = ticks;
			if (!keepMining(client)) {
				miningPos = null;
			}
		}
	}

	/** Schematic cells the player can reach, lowest layer first and nearest first within it. */
	private List<BlockPos> cellsInReach(ClientPlayerEntity player, double reach) {
		Vec3d eye = player.getEyePos();
		int range = (int) Math.ceil(reach);
		BlockPos center = BlockPos.ofFloored(eye);
		List<BlockPos> cells = new ArrayList<>();
		for (int y = -range; y <= range; y++) {
			for (int z = -range; z <= range; z++) {
				for (int x = -range; x <= range; x++) {
					BlockPos pos = center.add(x, y, z);
					if (placement.target(pos) != null && Vec3d.ofCenter(pos).squaredDistanceTo(eye) <= reach * reach) {
						cells.add(pos);
					}
				}
			}
		}
		cells.sort(Comparator.<BlockPos>comparingInt(BlockPos::getY)
				.thenComparingDouble(pos -> Vec3d.ofCenter(pos).squaredDistanceTo(eye)));
		return cells;
	}

	private void click(MinecraftClient client, PlacementPlanner.Plan plan) {
		BlockPos pos = plan.pos();
		retryAt.put(pos, ticks + RETRY_TICKS);
		if (client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND, plan.hit()).isAccepted()) {
			client.player.swingHand(Hand.MAIN_HAND);
			pulses.add(new Pulse(boxFor(client.world, pos, placement.target(pos)), System.nanoTime()));
		}
	}

	private void finishTurn(ClientPlayerEntity player) {
		turningFor = null;
		if (player != null) {
			player.setYaw(yawBefore);
			player.setPitch(pitchBefore);
		}
	}

	// ---- Inventory ----

	/** Inventory slot holding this item, hotbar first, or -1. */
	private static int findItem(ClientPlayerEntity player, Item item) {
		PlayerInventory inventory = player.getInventory();
		for (int slot = 0; slot < 36; slot++) {
			if (inventory.getStack(slot).isOf(item)) {
				return slot;
			}
		}
		return -1;
	}

	/** Selects a hotbar slot, or swaps the item into the hotbar first. */
	private static void hold(MinecraftClient client, int slot) {
		PlayerInventory inventory = client.player.getInventory();
		if (slot < PlayerInventory.getHotbarSize()) {
			inventory.setSelectedSlot(slot);
			return;
		}
		int hotbar = inventory.getSelectedSlot();
		for (int i = 0; i < PlayerInventory.getHotbarSize(); i++) {
			if (inventory.getStack(i).isEmpty()) {
				hotbar = i;
				break;
			}
		}
		client.interactionManager.clickSlot(client.player.playerScreenHandler.syncId, slot, hotbar, SlotActionType.SWAP, client.player);
		inventory.setSelectedSlot(hotbar);
	}

	// ---- Mining ----

	/** Never touches containers or other blocks that hold data, or the block under the player's feet. */
	private boolean canMine(MinecraftClient client, BlockPos pos, BlockState state) {
		if (state.isAir() || state.isReplaceable() || retryAt.containsKey(pos)) {
			return false;
		}
		if (state.hasBlockEntity()) {
			containerInTheWay = true;
			return false;
		}
		return state.getHardness(client.world, pos) >= 0.0f && !pos.equals(client.player.getBlockPos().down());
	}

	/** Mines for one more tick. Returns false once the block is gone or can't be mined. */
	private boolean keepMining(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		BlockState state = client.world.getBlockState(miningPos);
		Vec3d center = Vec3d.ofCenter(miningPos);
		if (state.isAir() || state.isReplaceable() || player.getEyePos().distanceTo(center) > MAX_REACH + 1.0) {
			return false;
		}
		if (++miningTicks > MINING_TIMEOUT_TICKS) {
			retryAt.put(miningPos, ticks + RETRY_TICKS * 20);
			return false;
		}
		if (miningTicks == 1) {
			player.getInventory().setSelectedSlot(bestTool(player, state));
		}
		Vec3d toEye = player.getEyePos().subtract(center);
		Direction side = Direction.getFacing(toEye.x, toEye.y, toEye.z);
		client.interactionManager.updateBlockBreakingProgress(miningPos, side);
		player.swingHand(Hand.MAIN_HAND);
		lastActionTick = ticks;
		return true;
	}

	private static int bestTool(ClientPlayerEntity player, BlockState state) {
		PlayerInventory inventory = player.getInventory();
		int best = inventory.getSelectedSlot();
		float bestSpeed = inventory.getStack(best).getMiningSpeedMultiplier(state);
		for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
			float toolSpeed = inventory.getStack(slot).getMiningSpeedMultiplier(state);
			if (toolSpeed > bestSpeed) {
				best = slot;
				bestSpeed = toolSpeed;
			}
		}
		return best;
	}

	// ---- Progress ----

	private void updateSurvey(MinecraftClient client) {
		int end = Math.min(placement.cellCount(), survey.next + CELLS_PER_TICK);
		Vec3d eye = client.player.getEyePos();
		for (int i = survey.next; i < end; i++) {
			BlockPos pos = placement.position(i);
			BlockState wanted = placement.target(pos);
			if (!BlockMatch.isBuildable(wanted)) {
				continue;
			}
			survey.total++;
			if (BlockMatch.matches(wanted, client.world.getBlockState(pos))) {
				survey.done++;
				continue;
			}
			if (!BlockMatch.isSecondHalf(wanted)) {
				survey.remaining.merge(BlockMatch.item(wanted), BlockMatch.isDoubleSlab(wanted) ? 2 : 1, Integer::sum);
			}
			double distance = Vec3d.ofCenter(pos).squaredDistanceTo(eye);
			if (distance < survey.nearestDistance) {
				survey.nearestDistance = distance;
				survey.nearest = pos;
			}
		}
		survey.next = end;
		if (end >= placement.cellCount()) {
			lastSurvey = survey;
			survey = new Survey();
			if (building && lastSurvey.done == lastSurvey.total) {
				pause();
			}
		}
	}

	public boolean isBuilding() {
		return building;
	}

	public boolean isPlaced() {
		return placement != null;
	}

	public String schematicName() {
		return schematic == null ? "" : schematic.name();
	}

	public int blocksDone() {
		return lastSurvey == null ? 0 : lastSurvey.done;
	}

	public int blocksTotal() {
		return lastSurvey == null ? 0 : lastSurvey.total;
	}

	@Override
	public String status() {
		if (loading) {
			return "Loading...";
		}
		if (message != null) {
			return message;
		}
		if (schematic == null) {
			return "No schematic yet";
		}
		if (placement == null) {
			return schematic.sizeX() + " x " + schematic.sizeY() + " x " + schematic.sizeZ() + ", press Place here";
		}
		if (lastSurvey == null) {
			return "Checking...";
		}
		if (lastSurvey.done == lastSurvey.total) {
			return "Finished";
		}
		if (!building) {
			return "Ready, press Start building";
		}
		if (ticks - lastActionTick < 30) {
			return miningPos != null ? "Mining" : "Building";
		}
		if (missingItem != null) {
			return "Need " + lastSurvey.remaining.getOrDefault(missingItem, 1) + " " + missingItem.getName().getString();
		}
		if (containerInTheWay) {
			return "A container is in the way";
		}
		if (lastSurvey.nearest != null) {
			return "Move closer, next block " + Math.round(Math.sqrt(lastSurvey.nearestDistance)) + "m away";
		}
		return "Waiting";
	}

	private void printMaterials() {
		ClientPlayerEntity player = MinecraftClient.getInstance().player;
		if (player == null || lastSurvey == null) {
			message = "Press Place here first";
			return;
		}
		Map<Item, Integer> have = new HashMap<>();
		for (int slot = 0; slot < 36; slot++) {
			ItemStack stack = player.getInventory().getStack(slot);
			if (!stack.isEmpty()) {
				have.merge(stack.getItem(), stack.getCount(), Integer::sum);
			}
		}
		player.sendMessage(Text.literal("Still needed for " + schematicName() + ":"), false);
		lastSurvey.remaining.entrySet().stream()
				.sorted(Map.Entry.<Item, Integer>comparingByValue().reversed())
				.forEach(entry -> {
					int owned = have.getOrDefault(entry.getKey(), 0);
					String colorCode = owned >= entry.getValue() ? "\u00a7a" : "\u00a7c";
					player.sendMessage(Text.literal("  " + entry.getKey().getName().getString() + " " + colorCode
							+ owned + " / " + entry.getValue()), false);
				});
		MinecraftClient.getInstance().setScreen(null);
	}

	// ---- Visuals ----

	private void updateGhosts(MinecraftClient client) {
		BlockPos center = client.player.getBlockPos();
		Vec3d eye = client.player.getEyePos();
		int minX = Math.max(placement.origin.getX(), center.getX() - GHOST_RADIUS);
		int minY = Math.max(placement.origin.getY(), center.getY() - GHOST_RADIUS);
		int minZ = Math.max(placement.origin.getZ(), center.getZ() - GHOST_RADIUS);
		int maxX = Math.min(placement.origin.getX() + placement.sizeX - 1, center.getX() + GHOST_RADIUS);
		int maxY = Math.min(placement.origin.getY() + placement.sizeY() - 1, center.getY() + GHOST_RADIUS);
		int maxZ = Math.min(placement.origin.getZ() + placement.sizeZ - 1, center.getZ() + GHOST_RADIUS);

		List<Ghost> found = new ArrayList<>();
		for (int y = minY; y <= maxY; y++) {
			for (int z = minZ; z <= maxZ; z++) {
				for (int x = minX; x <= maxX; x++) {
					BlockState wanted = placement.target(x, y, z);
					if (!BlockMatch.isBuildable(wanted)) {
						continue;
					}
					BlockPos pos = new BlockPos(x, y, z);
					BlockState actual = client.world.getBlockState(pos);
					if (BlockMatch.matches(wanted, actual)) {
						continue;
					}
					boolean wrong = !actual.isReplaceable();
					if (!wrong && isBuried(pos)) {
						continue;
					}
					MapColor mapColor = wanted.getMapColor(client.world, pos);
					int rgb = mapColor.color == 0 ? 0xE8F2FF : mapColor.color;
					found.add(new Ghost(boxFor(client.world, pos, wanted), rgb, wrong, Vec3d.ofCenter(pos).squaredDistanceTo(eye)));
				}
			}
		}
		if (found.size() > MAX_GHOSTS) {
			found.sort(Comparator.comparingDouble(Ghost::squaredDistance));
			found = new ArrayList<>(found.subList(0, MAX_GHOSTS));
		}
		ghosts = found;
	}

	/** Surrounded by other schematic blocks, so its ghost couldn't be seen anyway. */
	private boolean isBuried(BlockPos pos) {
		for (Direction side : Direction.values()) {
			BlockState neighbor = placement.target(pos.offset(side));
			if (neighbor == null || !neighbor.isOpaque()) {
				return false;
			}
		}
		return true;
	}

	private static Box boxFor(ClientWorld world, BlockPos pos, BlockState state) {
		VoxelShape shape = state.getOutlineShape(world, pos);
		Box box = shape.isEmpty() ? new Box(0.0, 0.0, 0.0, 1.0, 1.0, 1.0) : shape.getBoundingBox();
		return box.offset(pos).contract(0.03);
	}

	@Override
	public void drawWorld(Frustum frustum, float tickProgress) {
		if (placement == null) {
			return;
		}
		float time = (float) (System.nanoTime() / 1.0e9 % 3600.0);
		float fill = ghostFill.get() / 100.0f;
		for (Ghost ghost : ghosts) {
			Box box = ghost.box();
			if (!frustum.isVisible(box)) {
				continue;
			}
			if (ghost.wrong()) {
				GizmoDrawing.box(box.expand(0.05), DrawStyle.filledAndStroked(ColorUtil.withAlpha(WRONG_COLOR, 0.9f), 2.0f,
						ColorUtil.withAlpha(WRONG_COLOR, 0.15f)));
				continue;
			}
			int line = ColorUtil.withAlpha(waveColor(box, time), 0.75f);
			GizmoDrawing.box(box, fill > 0.0f
					? DrawStyle.filledAndStroked(line, 1.5f, ColorUtil.withAlpha(ghost.rgb(), fill))
					: DrawStyle.stroked(line, 1.5f));
		}

		BlockPos origin = placement.origin;
		Box frame = new Box(origin.getX(), origin.getY(), origin.getZ(), origin.getX() + placement.sizeX,
				origin.getY() + placement.sizeY(), origin.getZ() + placement.sizeZ).expand(0.02);
		GizmoDrawing.box(frame, DrawStyle.stroked(ColorUtil.withAlpha(color.rgb(), 0.9f), 2.0f));

		if (building && lastSurvey != null && lastSurvey.nearest != null && ticks - lastActionTick >= 30) {
			// Points out the next block, through walls, when the builder has run out of things in reach.
			float beat = 0.03f + 0.05f * (1.0f + (float) Math.sin(time * 5.0f));
			GizmoDrawing.box(new Box(lastSurvey.nearest).expand(beat), DrawStyle.stroked(0xFFFFFFFF, 2.5f)).ignoreOcclusion();
		}
		if (miningPos != null) {
			GizmoDrawing.box(new Box(miningPos).expand(0.01), DrawStyle.filledAndStroked(ColorUtil.opaque(WRONG_COLOR), 2.5f,
					ColorUtil.withAlpha(WRONG_COLOR, 0.25f)));
		}
		drawPulses();
	}

	/** The outline colour, with hue rippling along the build like slow northern lights. */
	private int waveColor(Box box, float time) {
		double along = box.minX * 0.35 + box.minY * 0.5 + box.minZ * 0.25;
		float hue = color.hue() + 0.07f * (float) Math.sin(along - time * 1.6f);
		return ColorUtil.hsvToRgb(hue, color.saturation(), color.value());
	}

	private void drawPulses() {
		long now = System.nanoTime();
		for (Iterator<Pulse> iterator = pulses.iterator(); iterator.hasNext(); ) {
			Pulse pulse = iterator.next();
			float age = (now - pulse.startedAt()) / 1.0e9f / PULSE_SECONDS;
			if (age >= 1.0f) {
				iterator.remove();
				continue;
			}
			float fade = (1.0f - age) * (1.0f - age);
			GizmoDrawing.box(pulse.box().expand(0.04 + 0.3 * age), DrawStyle.filledAndStroked(
					ColorUtil.withAlpha(color.rgb(), fade), 2.5f, ColorUtil.withAlpha(color.rgb(), fade * 0.35f)));
		}
	}
}
