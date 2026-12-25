package dev.firefly.module.impl.builder;

import net.minecraft.block.BlockState;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;

/** A schematic put somewhere in the world. The origin is its lowest north-west corner after rotation. */
final class Placement {
	final Schematic schematic;
	final BlockPos origin;
	final BlockRotation rotation;
	final int sizeX;
	final int sizeZ;
	private final BlockState[] palette;

	Placement(Schematic schematic, BlockPos origin, BlockRotation rotation) {
		this.schematic = schematic;
		this.origin = origin;
		this.rotation = rotation;
		boolean sideways = rotation == BlockRotation.CLOCKWISE_90 || rotation == BlockRotation.COUNTERCLOCKWISE_90;
		this.sizeX = sideways ? schematic.sizeZ() : schematic.sizeX();
		this.sizeZ = sideways ? schematic.sizeX() : schematic.sizeZ();
		this.palette = new BlockState[schematic.palette().length];
		for (int i = 0; i < palette.length; i++) {
			palette[i] = schematic.palette()[i].rotate(rotation);
		}
	}

	int sizeY() {
		return schematic.sizeY();
	}

	int cellCount() {
		return schematic.cells().length;
	}

	/** World position of a cell, counting along x, then z, then y. */
	BlockPos position(int index) {
		int layer = sizeX * sizeZ;
		int inLayer = index % layer;
		return new BlockPos(origin.getX() + inLayer % sizeX, origin.getY() + index / layer,
				origin.getZ() + inLayer / sizeX);
	}

	/** What should be at this world position, or null if it's outside the schematic. */
	BlockState target(int worldX, int worldY, int worldZ) {
		int x = worldX - origin.getX();
		int y = worldY - origin.getY();
		int z = worldZ - origin.getZ();
		if (x < 0 || y < 0 || z < 0 || x >= sizeX || y >= sizeY() || z >= sizeZ) {
			return null;
		}
		int sourceX = schematic.sizeX();
		int sourceZ = schematic.sizeZ();
		int cell = switch (rotation) {
			case NONE -> schematic.index(x, y, z);
			case CLOCKWISE_90 -> schematic.index(z, y, sourceZ - 1 - x);
			case CLOCKWISE_180 -> schematic.index(sourceX - 1 - x, y, sourceZ - 1 - z);
			case COUNTERCLOCKWISE_90 -> schematic.index(sourceX - 1 - z, y, x);
		};
		return palette[schematic.cells()[cell]];
	}

	BlockState target(BlockPos pos) {
		return target(pos.getX(), pos.getY(), pos.getZ());
	}
}
