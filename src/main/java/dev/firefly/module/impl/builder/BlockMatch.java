package dev.firefly.module.impl.builder;

import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;

/** Decides whether a block in the world counts as the one the schematic asks for. */
final class BlockMatch {
	/**
	 * Only properties set by how a block is placed. Others, such as fence connections, stair corners
	 * and redstone power, come from the surroundings and sort themselves out.
	 */
	private static final Set<String> PLACED_PROPERTIES = Set.of("facing", "axis", "half", "type", "face", "orientation");

	private BlockMatch() {
	}

	static boolean matches(BlockState wanted, BlockState actual) {
		if (wanted.getBlock() != actual.getBlock()) {
			return false;
		}
		for (Property<?> property : wanted.getProperties()) {
			if (isPlaced(wanted.getBlock(), property) && !wanted.get(property).equals(actual.get(property))) {
				return false;
			}
		}
		return true;
	}

	/** Whether placing this state is a step towards the wanted one. A double slab takes two single ones. */
	static boolean leadsTo(BlockState wanted, BlockState placed) {
		if (isDoubleSlab(wanted) && placed.getBlock() == wanted.getBlock()) {
			return true;
		}
		return matches(wanted, placed);
	}

	static boolean isDoubleSlab(BlockState state) {
		return state.getBlock() instanceof SlabBlock && state.get(Properties.SLAB_TYPE) == SlabType.DOUBLE;
	}

	static boolean needsDirection(BlockState state) {
		for (Property<?> property : state.getProperties()) {
			if (isPlaced(state.getBlock(), property)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isPlaced(Block block, Property<?> property) {
		String name = property.getName();
		return PLACED_PROPERTIES.contains(name) && !(name.equals("type") && block instanceof ChestBlock);
	}

	/** The top of a door or head of a bed appears by itself when the other half is placed. */
	static boolean isSecondHalf(BlockState state) {
		return state.contains(Properties.DOUBLE_BLOCK_HALF) && state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
				|| state.contains(Properties.BED_PART) && state.get(Properties.BED_PART) == BedPart.HEAD;
	}

	/** Whether this mod can build the block at all. Water, fire, portals and the like have no block item. */
	static boolean isBuildable(BlockState state) {
		return !state.isAir() && item(state) != Items.AIR;
	}

	static Item item(BlockState state) {
		return state.getBlock().asItem();
	}
}
