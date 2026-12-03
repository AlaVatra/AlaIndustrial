package dev.alaindustrial.core.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.alaindustrial.core.environment.WaterMillCells.Cell;
import dev.alaindustrial.core.environment.WaterMillCells.Water;
import org.junit.jupiter.api.Test;

/** The four drive cells travel as one number (MOD-1003). */
class WaterMillCellsTest {

	@Test
	void everyCombinationSurvivesThePacking() {
		Water[] waters = Water.values();
		int combinations = (int) Math.pow(waters.length, Cell.values().length);
		for (int combination = 0; combination < combinations; combination++) {
			int mask = 0;
			int flowing = 0;
			int rest = combination;
			for (Cell cell : Cell.values()) {
				Water water = waters[rest % waters.length];
				rest /= waters.length;
				mask = WaterMillCells.with(mask, cell, water);
				flowing += water == Water.FLOWING ? 1 : 0;
			}
			rest = combination;
			for (Cell cell : Cell.values()) {
				assertEquals(waters[rest % waters.length], WaterMillCells.at(mask, cell), cell + " of " + combination);
				rest /= waters.length;
			}
			assertEquals(flowing, WaterMillCells.flowing(mask), "driven cells of " + combination);
		}
	}
}
