package dev.firefly.module.impl.builder;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/** Reads .litematic files. All regions in a file are merged into one box. */
final class LitematicReader {
	private static final long MAX_NBT_BYTES = 512L * 1024L * 1024L;
	private static final long MAX_CELLS = 24_000_000L;

	private record Region(int x, int y, int z, int sizeX, int sizeY, int sizeZ, NbtCompound nbt) {
	}

	private LitematicReader() {
	}

	static Schematic read(Path file, String name) throws IOException {
		NbtCompound root = NbtIo.readCompressed(file, NbtSizeTracker.of(MAX_NBT_BYTES));
		NbtCompound regionsNbt = root.getCompoundOrEmpty("Regions");
		List<Region> regions = new ArrayList<>();
		for (String key : regionsNbt.getKeys()) {
			regions.add(region(regionsNbt.getCompoundOrEmpty(key)));
		}
		if (regions.isEmpty()) {
			throw new IOException("That isn't a .litematic file");
		}

		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		int maxZ = Integer.MIN_VALUE;
		for (Region region : regions) {
			minX = Math.min(minX, region.x);
			minY = Math.min(minY, region.y);
			minZ = Math.min(minZ, region.z);
			maxX = Math.max(maxX, region.x + region.sizeX);
			maxY = Math.max(maxY, region.y + region.sizeY);
			maxZ = Math.max(maxZ, region.z + region.sizeZ);
		}
		int sizeX = maxX - minX;
		int sizeY = maxY - minY;
		int sizeZ = maxZ - minZ;
		if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0 || (double) sizeX * sizeY * sizeZ > MAX_CELLS) {
			throw new IOException("That schematic is too big (" + sizeX + " x " + sizeY + " x " + sizeZ + ")");
		}

		List<BlockState> palette = new ArrayList<>();
		Map<BlockState, Integer> paletteIndex = new HashMap<>();
		BlockState air = Blocks.AIR.getDefaultState();
		palette.add(air);
		paletteIndex.put(air, 0);
		int[] cells = new int[sizeX * sizeY * sizeZ];
		int unknown = 0;

		for (Region region : regions) {
			NbtList states = region.nbt.getListOrEmpty("BlockStatePalette");
			if (states.isEmpty()) {
				throw new IOException("That schematic has no blocks in it");
			}
			int[] remap = new int[states.size()];
			for (int i = 0; i < remap.length; i++) {
				NbtCompound stateNbt = states.getCompoundOrEmpty(i);
				Identifier id = Identifier.tryParse(stateNbt.getString("Name", ""));
				if (id == null || !Registries.BLOCK.containsId(id)) {
					remap[i] = -1;
					continue;
				}
				BlockState state = NbtHelper.toBlockState(Registries.BLOCK, stateNbt);
				remap[i] = paletteIndex.computeIfAbsent(state.isAir() ? air : state, added -> {
					palette.add(added);
					return palette.size() - 1;
				});
			}

			long volume = (long) region.sizeX * region.sizeY * region.sizeZ;
			PackedInts packed;
			try {
				packed = new PackedInts(region.nbt.getLongArray("BlockStates").orElse(new long[0]), remap.length, volume);
			} catch (IllegalArgumentException e) {
				throw new IOException(e.getMessage(), e);
			}
			long source = 0L;
			for (int y = 0; y < region.sizeY; y++) {
				for (int z = 0; z < region.sizeZ; z++) {
					int target = ((region.y - minY + y) * sizeZ + region.z - minZ + z) * sizeX + region.x - minX;
					for (int x = 0; x < region.sizeX; x++) {
						int entry = packed.get(source++);
						int mapped = entry < remap.length ? remap[entry] : -1;
						if (mapped > 0) {
							cells[target + x] = mapped;
						} else if (mapped < 0) {
							unknown++;
						}
					}
				}
			}
		}
		return new Schematic(name, sizeX, sizeY, sizeZ, palette.toArray(new BlockState[0]), cells, unknown);
	}

	/** A region's size can be negative, which means it extends backwards from its position. */
	private static Region region(NbtCompound nbt) {
		NbtCompound position = nbt.getCompoundOrEmpty("Position");
		NbtCompound size = nbt.getCompoundOrEmpty("Size");
		int sizeX = size.getInt("x", 0);
		int sizeY = size.getInt("y", 0);
		int sizeZ = size.getInt("z", 0);
		return new Region(
				position.getInt("x", 0) + Math.min(0, sizeX + 1),
				position.getInt("y", 0) + Math.min(0, sizeY + 1),
				position.getInt("z", 0) + Math.min(0, sizeZ + 1),
				Math.abs(sizeX), Math.abs(sizeY), Math.abs(sizeZ), nbt);
	}
}
