package dev.alaindustrial.core.environment;

import dev.alaindustrial.core.environment.WaterMillCells.Cell;
import dev.alaindustrial.core.environment.WaterMillCells.Water;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;

/**
 * Where the wheel's four drive cells are and what water stands in them (MOD-352): one answer for the generator, its
 * window (MOD-1003) and the placement ghost (MOD-1004).
 *
 * <p><b>The cells are around the wheel, not around the block.</b> The wheel is not inside the mill: the renderer
 * pushes it {@link WaterMillWheelGeometry#DISC_PUSH} blocks along {@code FACING} and gives it a rim radius of
 * {@link WaterMillWheelGeometry#DISC_HALF_SIZE}, so its box spans the <em>front</em> cell plus one cell above, below
 * and to each side of it. Counting the mill block's own horizontal neighbours (what this did before MOD-352) meant
 * three of the four counted cells, the back one with the output port among them, never touched the wheel at all.
 *
 * <p>The four cells map onto how real water wheels are driven: below is undershot, above is overshot, and the two
 * sides are the horizontal rim sweep. The hub cell itself is deliberately NOT counted: it is where the axle sits, and
 * leaving it out keeps the maximum at a clean 4 EU/t with one unit per side of the wheel.
 *
 * <p>Only a current turns a wheel, so a still source block ({@link FluidState#isSource()}) does NOT count, only
 * flowing or falling water (MOD-188). That closes the "drop it in a still pool and it powers itself" exploit.
 */
public final class WaterMillDrive {

	private WaterMillDrive() {
	}

	/** The position of {@code cell} for a mill at {@code pos}; left is the left of a player facing the wheel. */
	public static BlockPos cell(BlockPos pos, Direction facing, Cell cell) {
		BlockPos front = pos.relative(facing);
		return switch (cell) {
			case TOP -> front.above();
			case BOTTOM -> front.below();
			case LEFT -> front.relative(facing.getClockWise());
			case RIGHT -> front.relative(facing.getCounterClockWise());
		};
	}

	/** What water stands at {@code at}. */
	public static Water waterAt(Level level, BlockPos at) {
		FluidState fluid = level.getFluidState(at);
		if (!fluid.is(FluidTags.WATER)) {
			return Water.NONE;
		}
		return fluid.isSource() ? Water.STILL : Water.FLOWING;
	}

	/** The four cells of a mill at {@code pos}, packed by {@link WaterMillCells}. */
	public static int mask(Level level, BlockPos pos, Direction facing) {
		int mask = 0;
		for (Cell cell : Cell.values()) {
			mask = WaterMillCells.with(mask, cell, waterAt(level, cell(pos, facing, cell)));
		}
		return mask;
	}
}
