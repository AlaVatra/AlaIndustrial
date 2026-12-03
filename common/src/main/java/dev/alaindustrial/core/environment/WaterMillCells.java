package dev.alaindustrial.core.environment;

/**
 * The four cells the water wheel sweeps and what stands in each, as one sync value (MOD-1003). No Minecraft imports,
 * so the L1 lane pins the packing. The low four bits say "a current drives this cell", the next four "water stands in
 * it", which drives nothing; a cell's bit is its ordinal in {@link Cell}.
 */
public final class WaterMillCells {

	/** The cells in the order of the bits, named as a player facing the wheel sees them. */
	public enum Cell { TOP, BOTTOM, LEFT, RIGHT }

	/** What one cell holds. */
	public enum Water { NONE, STILL, FLOWING }

	private static final int STILL_SHIFT = 4;
	private static final int FLOWING_BITS = 0xF;

	private WaterMillCells() {
	}

	/** {@code mask} with {@code water} recorded for {@code cell}, which must not be recorded in it yet. */
	public static int with(int mask, Cell cell, Water water) {
		return switch (water) {
			case NONE -> mask;
			case STILL -> mask | 1 << cell.ordinal() + STILL_SHIFT;
			case FLOWING -> mask | 1 << cell.ordinal();
		};
	}

	/** What {@code mask} says stands in {@code cell}. */
	public static Water at(int mask, Cell cell) {
		if ((mask & 1 << cell.ordinal()) != 0) {
			return Water.FLOWING;
		}
		return (mask & 1 << cell.ordinal() + STILL_SHIFT) != 0 ? Water.STILL : Water.NONE;
	}

	/** How many cells a current drives, 0 to 4. */
	public static int flowing(int mask) {
		return Integer.bitCount(mask & FLOWING_BITS);
	}
}
