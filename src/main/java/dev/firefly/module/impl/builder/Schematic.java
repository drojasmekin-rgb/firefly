package dev.firefly.module.impl.builder;

import net.minecraft.block.BlockState;

/** An imported build: a box of cells, each pointing at a block state in the palette. */
record Schematic(String name, int sizeX, int sizeY, int sizeZ, BlockState[] palette, int[] cells, int unknownBlocks) {
	int index(int x, int y, int z) {
		return (y * sizeZ + z) * sizeX + x;
	}
}
