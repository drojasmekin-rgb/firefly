package dev.firefly.test;

import dev.firefly.gui.FireflyScreen;
import dev.firefly.module.ModuleManager;
import dev.firefly.module.impl.HighlighterModule;
import dev.firefly.module.impl.builder.LitematicBuilderModule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.BlockFace;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.lwjgl.glfw.GLFW;

/** Plays through both modules in the real game. Run with: gradlew runClientGameTest */
public final class FireflyClientTest implements FabricClientGameTest {
	private static final int SIZE_X = 5;
	private static final int SIZE_Y = 3;
	private static final int SIZE_Z = 3;
	private static final BlockPos FIRST = new BlockPos(20, -60, 20);
	private static final BlockPos SECOND = new BlockPos(40, -60, 20);

	private final Map<BlockPos, BlockState> build = design();

	@Override
	public void runTest(ClientGameTestContext ctx) {
		ctx.getInput().resizeWindow(1280, 720);
		ctx.runOnClient(client -> client.options.getGuiScale().setValue(3));
		ctx.waitTicks(5);
		try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
			world.getClientWorld().waitForChunksRender();
			command(world, "gamemode survival @a", "difficulty peaceful", "time set 6000");
			highlighter(ctx, world);
			builder(ctx, world);
		}
		log("ALL CHECKS PASSED");
	}

	// ---- Highlighter ----

	private void highlighter(ClientGameTestContext ctx, TestSingleplayerContext world) {
		command(world, "fill -4 -60 6 4 -57 6 stone_bricks", "summon mannequin 2 -60 9", "summon mannequin -6 -60 7",
				"summon cow 0 -60 9", "tp @a 0.5 -60 0.5 0 0");
		ctx.waitTicks(20);

		ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_ALT);
		ctx.waitForScreen(FireflyScreen.class);
		ctx.waitTicks(10);
		shot(ctx, "1_menu");
		// The first card, in GUI coordinates: 427 x 240 at this size.
		clickGui(ctx, 170, 65);
		check(ctx.computeOnClient(client -> ModuleManager.HIGHLIGHTER.isEnabled()), "clicking the card turns Highlighter on");
		ctx.waitTicks(10);
		String status = ctx.computeOnClient(client -> ModuleManager.HIGHLIGHTER.status());
		check(status.startsWith("2 found"), "both NPCs found, cow and self ignored: " + status);
		ctx.runOnClient(client -> client.setScreen(null));
		ctx.waitTicks(10);
		shot(ctx, "2_highlighter");
		ctx.runOnClient(client -> ModuleManager.HIGHLIGHTER.style.set(HighlighterModule.Style.GLOW));
		ctx.waitTicks(5);
		shot(ctx, "3_glow_only");
		ctx.runOnClient(client -> ModuleManager.HIGHLIGHTER.setEnabled(false));
	}

	// ---- Builder ----

	private void builder(ClientGameTestContext ctx, TestSingleplayerContext world) {
		LitematicBuilderModule builder = ModuleManager.LITEMATIC_BUILDER;
		Path file;
		try {
			file = Files.createTempDirectory("firefly").resolve("Test house.litematic");
			NbtIo.writeCompressed(litematic(), file);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
		ctx.runOnClient(client -> builder.importFile(file));
		ctx.waitFor(client -> builder.schematicName().equals("Test house"), 200);
		log("ok: litematic imported");

		command(world, "clear @a", "give @a iron_shovel", "give @a iron_pickaxe", "give @a iron_axe");
		giveMaterials(world);
		// Dirt and stone in the way, a tree-like log outside, and a full barrel that must survive.
		command(world, "fill 20 -60 20 22 -59 21 dirt", "setblock 24 -60 22 stone", "setblock 23 -59 21 cobblestone",
				"setblock 20 -60 22 barrel", "setblock 19 -60 20 oak_log", "tp @a 22.5 -60 18.5 0 10");
		ctx.waitTicks(20);
		ctx.runOnClient(client -> {
			builder.speed.set(20);
			builder.place(FIRST, BlockRotation.NONE);
		});
		ctx.waitTicks(20);
		command(world, "tp @a 18 -58 14.5 -35 18");
		ctx.waitTicks(20);
		shot(ctx, "4_ghost");
		command(world, "tp @a 22.5 -60 18.5 0 10");
		ctx.runOnClient(client -> builder.speed.set(6));
		check(ctx.computeOnClient(client -> builder.start()), "building starts");
		ctx.waitTicks(50);
		shot(ctx, "5_building");
		ctx.runOnClient(client -> builder.speed.set(20));
		ctx.waitTicks(550);
		log("status with the barrel in the way: " + ctx.computeOnClient(client -> builder.status()));
		check(world.getServer().computeOnServer(server -> server.getOverworld().getBlockState(FIRST.add(0, 0, 2)).isOf(Blocks.BARREL)),
				"barrel in the way wasn't broken");
		command(world, "setblock 20 -60 22 air");
		finish(ctx, world, builder, "first build", 22.5, 24.5, 180);
		verify(world, FIRST, BlockRotation.NONE);
		check(world.getServer().computeOnServer(server -> server.getOverworld().getBlockState(new BlockPos(19, -60, 20)).isOf(Blocks.OAK_LOG)),
				"blocks outside the schematic weren't touched");
		command(world, "tp @a 18 -58 14.5 -35 18");
		ctx.waitTicks(10);
		shot(ctx, "6_finished");

		// Settings page.
		ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_ALT);
		ctx.waitForScreen(FireflyScreen.class);
		ctx.waitTicks(10);
		scaledClick(ctx, 170, 110, GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(10);
		shot(ctx, "7_builder_settings");
		ctx.runOnClient(client -> client.setScreen(null));

		// Same build, turned a quarter.
		command(world, "clear @a");
		giveMaterials(world);
		command(world, "tp @a 38.5 -60 22.5 -90 10");
		ctx.waitTicks(20);
		ctx.runOnClient(client -> {
			builder.place(SECOND, BlockRotation.CLOCKWISE_90);
			builder.start();
		});
		ctx.waitTicks(200);
		finish(ctx, world, builder, "rotated build", 44.5, 22.5, 90);
		verify(world, SECOND, BlockRotation.CLOCKWISE_90);
	}

	/** Lets the builder finish, swapping sides so everything comes into reach. */
	private void finish(ClientGameTestContext ctx, TestSingleplayerContext world, LitematicBuilderModule builder, String name,
			double x, double z, int yaw) {
		command(world, "tp @a " + x + " -60 " + z + " " + yaw + " 10");
		try {
			ctx.waitFor(client -> !builder.isBuilding(), 1200);
		} catch (AssertionError e) {
			shot(ctx, "stuck");
			log("stuck: " + ctx.computeOnClient(client -> builder.status() + " " + builder.blocksDone() + "/" + builder.blocksTotal()));
			throw e;
		}
		String progress = ctx.computeOnClient(client -> builder.blocksDone() + "/" + builder.blocksTotal() + " " + builder.status());
		check(progress.endsWith("Finished"), name + " completes: " + progress);
	}

	private void verify(TestSingleplayerContext world, BlockPos origin, BlockRotation rotation) {
		List<String> problems = world.getServer().computeOnServer(server -> {
			List<String> found = new ArrayList<>();
			build.forEach((pos, state) -> {
				BlockPos at = rotation == BlockRotation.NONE ? origin.add(pos)
						: origin.add(SIZE_Z - 1 - pos.getZ(), pos.getY(), pos.getX());
				BlockState wanted = state.rotate(rotation);
				BlockState actual = server.getOverworld().getBlockState(at);
				if (actual.getBlock() != wanted.getBlock()) {
					found.add(at.toShortString() + ": wanted " + wanted + ", got " + actual);
					return;
				}
				for (Property<?> property : List.<Property<?>>of(Properties.FACING, Properties.HORIZONTAL_FACING, Properties.AXIS,
						Properties.BLOCK_HALF, Properties.SLAB_TYPE, Properties.BLOCK_FACE)) {
					if (wanted.contains(property) && !wanted.get(property).equals(actual.get(property))) {
						found.add(at.toShortString() + ": wanted " + wanted + ", got " + actual);
					}
				}
			});
			return found;
		});
		problems.forEach(problem -> log("WRONG " + problem));
		check(problems.isEmpty(), "all " + build.size() + " blocks correct on the server, rotation " + rotation);
	}

	private static Map<BlockPos, BlockState> design() {
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		for (int x = 0; x < SIZE_X; x++) {
			for (int z = 0; z < SIZE_Z; z++) {
				blocks.put(new BlockPos(x, 0, z), Blocks.OAK_PLANKS.getDefaultState());
			}
		}
		blocks.put(new BlockPos(0, 0, 2), Blocks.STONE_BRICKS.getDefaultState());
		Direction[] facings = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
		for (int i = 0; i < 4; i++) {
			blocks.put(new BlockPos(i, 1, 2), Blocks.STONE_BRICK_STAIRS.getDefaultState()
					.with(Properties.HORIZONTAL_FACING, facings[i])
					.with(Properties.BLOCK_HALF, i % 2 == 0 ? BlockHalf.TOP : BlockHalf.BOTTOM));
		}
		blocks.put(new BlockPos(4, 1, 2), Blocks.OAK_LOG.getDefaultState().with(Properties.AXIS, Direction.Axis.X));
		blocks.put(new BlockPos(4, 1, 1), Blocks.OAK_LOG.getDefaultState().with(Properties.AXIS, Direction.Axis.Y));
		blocks.put(new BlockPos(4, 1, 0), Blocks.OAK_LOG.getDefaultState().with(Properties.AXIS, Direction.Axis.Z));
		blocks.put(new BlockPos(3, 1, 1), Blocks.WALL_TORCH.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.WEST));
		blocks.put(new BlockPos(1, 1, 0), Blocks.OAK_DOOR.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.SOUTH));
		blocks.put(new BlockPos(1, 2, 0), Blocks.OAK_DOOR.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.SOUTH)
				.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
		blocks.put(new BlockPos(0, 1, 0), Blocks.PISTON.getDefaultState().with(Properties.FACING, Direction.UP));
		blocks.put(new BlockPos(3, 1, 0), Blocks.CHEST.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH));
		blocks.put(new BlockPos(0, 2, 2), Blocks.STONE_BRICK_SLAB.getDefaultState().with(Properties.SLAB_TYPE, SlabType.DOUBLE));
		blocks.put(new BlockPos(1, 2, 2), Blocks.STONE_BRICK_SLAB.getDefaultState().with(Properties.SLAB_TYPE, SlabType.TOP));
		blocks.put(new BlockPos(2, 2, 2), Blocks.STONE_BRICK_SLAB.getDefaultState().with(Properties.SLAB_TYPE, SlabType.BOTTOM));
		blocks.put(new BlockPos(4, 2, 2), Blocks.STONE_BUTTON.getDefaultState().with(Properties.BLOCK_FACE, BlockFace.FLOOR)
				.with(Properties.HORIZONTAL_FACING, Direction.EAST));
		return blocks;
	}

	private static void giveMaterials(TestSingleplayerContext world) {
		for (String item : List.of("oak_planks 20", "stone_bricks 4", "stone_brick_stairs 8", "oak_log 6", "torch 4", "oak_door 2",
				"piston 2", "chest 2", "stone_brick_slab 8", "stone_button 2")) {
			command(world, "give @a " + item);
		}
	}

	/** A one-region file with negative sizes, which Litematica writes when the corners are picked backwards. */
	private NbtCompound litematic() {
		List<BlockState> palette = new ArrayList<>();
		palette.add(Blocks.AIR.getDefaultState());
		int volume = SIZE_X * SIZE_Y * SIZE_Z;
		int[] cells = new int[volume];
		build.forEach((pos, state) -> {
			if (!palette.contains(state)) {
				palette.add(state);
			}
			cells[(pos.getY() * SIZE_Z + pos.getZ()) * SIZE_X + pos.getX()] = palette.indexOf(state);
		});
		int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
		long[] packed = new long[(volume * bits + 63) / 64];
		for (int i = 0; i < volume; i++) {
			for (int bit = 0; bit < bits; bit++) {
				if ((cells[i] >> bit & 1) != 0) {
					int at = i * bits + bit;
					packed[at / 64] |= 1L << at % 64;
				}
			}
		}
		NbtList states = new NbtList();
		palette.forEach(state -> states.add(NbtHelper.fromBlockState(state)));
		NbtCompound region = new NbtCompound();
		region.put("Position", vector(0, 0, 0));
		region.put("Size", vector(-SIZE_X, SIZE_Y, -SIZE_Z));
		region.put("BlockStatePalette", states);
		region.putLongArray("BlockStates", packed);
		NbtCompound regions = new NbtCompound();
		regions.put("Main", region);
		NbtCompound root = new NbtCompound();
		root.putInt("Version", 7);
		root.put("Regions", regions);
		return root;
	}

	private static NbtCompound vector(int x, int y, int z) {
		NbtCompound nbt = new NbtCompound();
		nbt.putInt("x", x);
		nbt.putInt("y", y);
		nbt.putInt("z", z);
		return nbt;
	}

	// ---- Helpers ----

	private static void command(TestSingleplayerContext world, String... commands) {
		for (String command : commands) {
			world.getServer().runCommand(command);
		}
	}

	private static void clickGui(ClientGameTestContext ctx, int x, int y) {
		scaledClick(ctx, x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
	}

	private static void scaledClick(ClientGameTestContext ctx, int x, int y, int button) {
		int scale = ctx.computeOnClient(client -> client.getWindow().getScaleFactor());
		ctx.getInput().setCursorPos(x * scale, y * scale);
		ctx.waitTick();
		ctx.getInput().pressMouse(button);
		ctx.waitTicks(2);
	}

	/**
	 * Saves the last frame the game drew by itself, like F2 does. The test API's own screenshots are drawn
	 * outside the normal frame, where the game doesn't collect overlay shapes, so boxes never show in them.
	 */
	private static void shot(ClientGameTestContext ctx, String name) {
		ctx.waitTicks(4);
		ctx.runOnClient(client -> ScreenshotRecorder.saveScreenshot(client.runDirectory, name + ".png",
				client.getFramebuffer(), 1, message -> log("screenshot " + message.getString())));
		ctx.waitTicks(4);
	}

	private static void check(boolean passed, String what) {
		log((passed ? "ok: " : "FAILED: ") + what);
		if (!passed) {
			throw new AssertionError(what);
		}
	}

	private static void log(String line) {
		System.out.println("[FireflyTest] " + line);
	}
}
