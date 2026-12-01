package dev.alaindustrial.core.quarry;

import dev.alaindustrial.core.structure.QuarryFrameScan;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The frame a quarry controller projects (Quarry 1.0, MOD-952): every block of a complete frame of the chosen size and
 * turn, placed around the controller, for the ghost the player builds by and the list of materials.
 *
 * <p>The controller is the anchor: it stands where a finished frame has it, in the corner cell of the bottom head layer
 * of its tower, and the frame grows away from it. In the frame's own axes - {@code a} along the two paths, {@code c}
 * across them, the way the bridge lies - the layout is the demo stand's ({@code QuarryStand}): four towers of the
 * designer's {@value QuarryFrameScan#TOWER} x {@value QuarryFrameScan#TOWER} footprint, two paths as wide as a head and
 * {@value QuarryFrameScan#PATH_LAYERS} layers tall, the bridge over the middle of the paths with a saddle at each end,
 * the cart on it. The turn rotates the whole frame a quarter at a time about the controller.
 *
 * <p>Minecraft-free on purpose: the client builds the ghost from it and the screen counts the materials from it, and an
 * L1 test holds both to the frame the scanner accepts.
 */
public final class QuarryProjection {

	/** A part of the frame, as the ghost shows it and the materials list counts it. */
	public enum Part {
		FOUNDATION, SCAFFOLD, HEAD, CONTROLLER, RAIL, BRIDGE, CART
	}

	/**
	 * One block of the projected frame.
	 *
	 * @param dx offset from the controller, east
	 * @param dy offset from the controller, up
	 * @param dz offset from the controller, south
	 * @param part what goes there
	 * @param alongX for a rail or a bridge beam: whether it lies along X (else along Z)
	 */
	public record Cell(int dx, int dy, int dz, Part part, boolean alongX) {
	}

	/** Quarter turns there are. */
	public static final int TURNS = 4;

	private static final int T = QuarryFrameScan.TOWER;

	private QuarryProjection() {
	}

	/**
	 * Every block of a frame with {@code spanAlong} cells between the towers along the paths and {@code spanAcross}
	 * across them, turned {@code turn} quarters clockwise (seen from above) about the controller.
	 */
	public static List<Cell> cells(int spanAlong, int spanAcross, int turn) {
		List<Cell> out = new ArrayList<>();
		int farA = T + spanAlong;
		int farC = T + spanAcross;
		int head = QuarryFrameScan.HEAD_HEIGHT;
		int[][] towers = {{0, 0}, {farA, 0}, {0, farC}, {farA, farC}};
		for (int[] tower : towers) {
			for (int da = 0; da < T; da++) {
				for (int dc = 0; dc < T; dc++) {
					int a = tower[0] + da;
					int c = tower[1] + dc;
					for (int y = 0; y < QuarryFrameScan.FOUNDATION_LAYERS; y++) {
						add(out, a, y - head, c, Part.FOUNDATION, false, turn);
					}
					for (int y = QuarryFrameScan.FOUNDATION_LAYERS; y < head; y++) {
						add(out, a, y - head, c, Part.SCAFFOLD, false, turn);
					}
					for (int y = 0; y < QuarryFrameScan.HEAD_LAYERS; y++) {
						boolean controller = a == 0 && c == 0 && y == 0;
						add(out, a, y, c, controller ? Part.CONTROLLER : Part.HEAD, false, turn);
					}
				}
			}
		}
		int top = QuarryFrameScan.PATH_LAYERS - 1;
		for (int y = 0; y <= top; y++) {
			for (int a = T; a < farA; a++) {
				for (int row = 0; row < T; row++) {
					add(out, a, y, row, Part.RAIL, true, turn);
					add(out, a, y, farC + row, Part.RAIL, true, turn);
				}
			}
		}
		int bridge = T + spanAlong / 2;
		for (int c = T; c < farC; c++) {
			add(out, bridge, top, c, Part.BRIDGE, false, turn);
		}
		for (int c = 0; c < farC + T; c++) {
			if (c > T && c < farC - 1) {
				continue; // the saddles: over each path and one cell into the pit
			}
			add(out, bridge, top + 1, c, Part.BRIDGE, false, turn);
		}
		// The cart stands on the bridge between its saddles, a layer up.
		add(out, bridge, top + 1, (farC + T - 1) / 2, Part.CART, false, turn);
		return out;
	}

	/** How many of each part the frame takes. */
	public static Map<Part, Integer> materials(int spanAlong, int spanAcross) {
		Map<Part, Integer> counts = new EnumMap<>(Part.class);
		for (Cell cell : cells(spanAlong, spanAcross, 0)) {
			counts.merge(cell.part(), 1, Integer::sum);
		}
		return counts;
	}

	/** Adds the frame-axis cell {@code (a, y, c)} turned into the world's axes. */
	private static void add(List<Cell> out, int a, int y, int c, Part part, boolean alongPaths, int turn) {
		int dx;
		int dz;
		switch (Math.floorMod(turn, TURNS)) {
			case 1 -> {
				dx = -c;
				dz = a;
			}
			case 2 -> {
				dx = -a;
				dz = -c;
			}
			case 3 -> {
				dx = c;
				dz = -a;
			}
			default -> {
				dx = a;
				dz = c;
			}
		}
		boolean even = Math.floorMod(turn, 2) == 0;
		out.add(new Cell(dx, y, dz, part, even == alongPaths));
	}
}
