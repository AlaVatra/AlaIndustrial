package dev.alaindustrial.core.quarry;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.alaindustrial.core.quarry.QuarryProjection.Cell;
import dev.alaindustrial.core.quarry.QuarryProjection.Part;
import dev.alaindustrial.core.structure.QuarryFrameScan;
import dev.alaindustrial.core.structure.QuarryFrameScan.Kind;
import dev.alaindustrial.core.structure.QuarryFrameScan.Limits;
import dev.alaindustrial.core.structure.QuarryFrameScan.Result;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * L1 for {@link QuarryProjection} (MOD-952, Quarry 1.0): the frame the controller projects is a frame the scanner
 * accepts, at every size and every turn. A ghost the player builds by and then reads "not formed" from would be worse
 * than no ghost, so each case runs the real {@link QuarryFrameScan} over the projected blocks.
 */
class QuarryProjectionTest {

	private static final Limits LIMITS = new Limits(5, new int[] {9, 17, 33});
	private static final int CX = 100;
	private static final int CY = 70;
	private static final int CZ = -40;

	@ParameterizedTest(name = "{0} x {1}, turn {2}")
	@CsvSource({
		"5, 5, 0", "5, 5, 1", "5, 5, 2", "5, 5, 3",
		"9, 5, 0", "9, 5, 1", "9, 5, 2", "9, 5, 3",
		"5, 9, 0", "5, 9, 3",
		"9, 9, 1", "8, 6, 2",
		"17, 13, 0", "17, 13, 3",
		"33, 33, 2"
	})
	void theProjectedFrameIsOneTheScannerAccepts(int along, int across, int turn) {
		int tier = Math.max(along, across) <= 9 ? 1 : Math.max(along, across) <= 17 ? 2 : 3;
		Map<Long, Kind> world = new HashMap<>();
		for (Cell cell : QuarryProjection.cells(along, across, turn)) {
			Kind previous = world.put(key(CX + cell.dx(), CY + cell.dy(), CZ + cell.dz()), kind(cell, tier));
			assertEquals(null, previous, "two parts in one cell at " + cell);
		}
		Result result = QuarryFrameScan.scan((x, y, z) -> world.getOrDefault(key(x, y, z), Kind.OTHER), CX, CY, CZ,
				LIMITS);
		assertEquals(QuarryFrameScan.Status.FORMED, result.status(),
				"the projected frame must form, the scanner says " + result.status() + " at " + result.x() + " "
						+ result.y() + " " + result.z());
		boolean alongX = turn % 2 == 0;
		assertEquals(alongX ? along : across, result.spanX(), "span along X");
		assertEquals(alongX ? across : along, result.spanZ(), "span along Z");
		assertEquals(tier, result.tier(), "tier");
	}

	@ParameterizedTest(name = "{0} x {1}")
	@CsvSource({"5, 5", "9, 9", "17, 9"})
	void theMaterialsCountEveryBlockOnce(int along, int across) {
		Map<Part, Integer> counts = QuarryProjection.materials(along, across);
		int t = QuarryFrameScan.TOWER;
		assertEquals(4 * t * t * QuarryFrameScan.FOUNDATION_LAYERS, counts.get(Part.FOUNDATION));
		assertEquals(4 * t * t * QuarryFrameScan.SCAFFOLD_LAYERS, counts.get(Part.SCAFFOLD));
		assertEquals(4 * t * t * QuarryFrameScan.HEAD_LAYERS - 1, counts.get(Part.HEAD));
		assertEquals(1, counts.get(Part.CONTROLLER));
		assertEquals(2 * t * QuarryFrameScan.PATH_LAYERS * along, counts.get(Part.RAIL));
		assertEquals(1, counts.get(Part.CART));
	}

	private static Kind kind(Cell cell, int tier) {
		return switch (cell.part()) {
			case FOUNDATION -> tier == 1 ? Kind.FOUNDATION_1 : tier == 2 ? Kind.FOUNDATION_2 : Kind.FOUNDATION_3;
			case SCAFFOLD -> Kind.SCAFFOLD;
			case HEAD -> Kind.HEAD;
			case CONTROLLER -> Kind.CONTROLLER;
			case RAIL -> cell.alongX() ? Kind.RAIL_X : Kind.RAIL_Z;
			case BRIDGE -> cell.alongX() ? Kind.BRIDGE_X : Kind.BRIDGE_Z;
			case CART -> Kind.CART;
		};
	}

	private static long key(int x, int y, int z) {
		return ((long) x & 0x1FFFFF) | (((long) y & 0xFFFFF) << 21) | (((long) z & 0x1FFFFF) << 41);
	}
}
