package dev.firefly.module.impl.builder;

import dev.firefly.mixin.BlockItemAccessor;
import net.minecraft.block.AbstractSignBlock;
import net.minecraft.block.AnvilBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CakeBlock;
import net.minecraft.block.CartographyTableBlock;
import net.minecraft.block.ComparatorBlock;
import net.minecraft.block.CraftingTableBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.GrindstoneBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.LoomBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.RepeaterBlock;
import net.minecraft.block.StonecutterBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Works out where to click, and which way to face, so a block comes out as the schematic wants it. */
final class PlacementPlanner {
	private static final float[][] LOOKS = {
			{0, 0}, {90, 0}, {180, 0}, {-90, 0},
			{0, 90}, {90, 90}, {180, 90}, {-90, 90},
			{0, -90}, {90, -90}, {180, -90}, {-90, -90},
	};

	record Plan(BlockPos pos, BlockHitResult hit, float yaw, float pitch, boolean turns) {
	}

	private PlacementPlanner() {
	}

	/** Returns null if the block can't be placed from here yet, for example because nothing supports it. */
	static Plan plan(ClientPlayerEntity player, World world, BlockPos pos, BlockState wanted, ItemStack stack, double reach) {
		if (!(stack.getItem() instanceof BlockItem item)) {
			return null;
		}
		float yaw = player.getYaw();
		float pitch = player.getPitch();
		Plan plan = tryLook(player, world, pos, wanted, stack, item, reach, yaw, pitch, false);
		if (plan == null && BlockMatch.needsDirection(wanted)) {
			for (float[] look : LOOKS) {
				plan = tryLook(player, world, pos, wanted, stack, item, reach, look[0], look[1], true);
				if (plan != null) {
					break;
				}
			}
			player.setYaw(yaw);
			player.setPitch(pitch);
		}
		return plan;
	}

	private static Plan tryLook(ClientPlayerEntity player, World world, BlockPos pos, BlockState wanted, ItemStack stack,
			BlockItem item, double reach, float yaw, float pitch, boolean turns) {
		player.setYaw(yaw);
		player.setPitch(pitch);
		BlockState current = world.getBlockState(pos);
		if (current.getBlock() == wanted.getBlock() && BlockMatch.isDoubleSlab(wanted)) {
			for (Direction face : new Direction[] {Direction.UP, Direction.DOWN}) {
				BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos), face, pos, false);
				if (works(player, pos, wanted, stack, item, hit)) {
					return new Plan(pos, hit, yaw, pitch, turns);
				}
			}
			return null;
		}
		for (Direction side : Direction.values()) {
			BlockPos support = pos.offset(side);
			BlockState supportState = world.getBlockState(support);
			if (supportState.isReplaceable() || supportState.getOutlineShape(world, support).isEmpty()
					|| opensWhenClicked(supportState) && !player.isSneaking()) {
				continue;
			}
			// High and low on a side face give top and bottom slabs, stairs and trapdoors.
			boolean vertical = side.getOffsetY() != 0;
			for (int half = 0; half < (vertical ? 1 : 2); half++) {
				double y = pos.getY() + (vertical ? 0.5 + side.getOffsetY() * 0.5 : half == 0 ? 0.25 : 0.75);
				Vec3d point = new Vec3d(pos.getX() + 0.5 + side.getOffsetX() * 0.5, y, pos.getZ() + 0.5 + side.getOffsetZ() * 0.5);
				if (player.getEyePos().squaredDistanceTo(point) > reach * reach) {
					continue;
				}
				BlockHitResult hit = new BlockHitResult(point, side.getOpposite(), support, false);
				if (works(player, pos, wanted, stack, item, hit)) {
					return new Plan(pos, hit, yaw, pitch, turns);
				}
			}
		}
		return null;
	}

	private static boolean works(ClientPlayerEntity player, BlockPos pos, BlockState wanted, ItemStack stack, BlockItem item,
			BlockHitResult hit) {
		ItemPlacementContext context = new ItemPlacementContext(player, Hand.MAIN_HAND, stack, hit);
		if (!context.canPlace() || !context.getBlockPos().equals(pos)) {
			return false;
		}
		context = item.getPlacementContext(context);
		if (context == null) {
			return false;
		}
		BlockState placed = ((BlockItemAccessor) item).firefly$getPlacementState(context);
		return placed != null && BlockMatch.leadsTo(wanted, placed);
	}

	/** Clicking these uses them instead of placing against them, unless the player is sneaking. */
	private static boolean opensWhenClicked(BlockState state) {
		Block block = state.getBlock();
		return state.hasBlockEntity() || block instanceof CraftingTableBlock || block instanceof DoorBlock
				|| block instanceof TrapdoorBlock || block instanceof FenceGateBlock || block instanceof ButtonBlock
				|| block instanceof LeverBlock || block instanceof AnvilBlock || block instanceof BedBlock
				|| block instanceof NoteBlock || block instanceof RepeaterBlock || block instanceof ComparatorBlock
				|| block instanceof GrindstoneBlock || block instanceof StonecutterBlock || block instanceof LoomBlock
				|| block instanceof CartographyTableBlock || block instanceof CakeBlock || block instanceof AbstractSignBlock;
	}
}
