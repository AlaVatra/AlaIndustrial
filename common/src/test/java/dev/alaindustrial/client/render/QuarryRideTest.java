package dev.alaindustrial.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.alaindustrial.block.entity.quarry.QuarryFrameLayout;
import dev.alaindustrial.block.entity.quarry.QuarryFramePlacements;
import dev.alaindustrial.block.entity.quarry.QuarryFramePlacements.Part;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;

/** The top plates of a running quarry never lie in one plane over one another (MOD-1039). */
class QuarryRideTest {

	/** Planes nearer than this, in pixels, flicker. */
	private static final double APART = 0.1D;
	private static final double PIXELS = 16.0D;

	private record Top(Part part, double y, double minX, double maxX, double minZ, double maxZ) {

		boolean flickersWith(Top other) {
			return part != other.part && Math.abs(y - other.y) < APART
					&& Math.min(maxX, other.maxX) - Math.max(minX, other.minX) > APART
					&& Math.min(maxZ, other.maxZ) - Math.max(minZ, other.minZ) > APART;
		}
	}

	@Test
	void noTwoTopPlatesShareAPlaneWhereverTheBridgeAndTheCartStand() {
		assertEquals(List.of(), flickers(part -> QuarryRide.lower(part)));
	}

	/** The check finds what shipped in 0.1.242: the saddle riding level with the cart. */
	@Test
	void aSaddleLevelWithTheCartIsFound() {
		assertFalse(flickers(part -> part == Part.SADDLE ? QuarryRide.LOWER : QuarryRide.lower(part)).isEmpty());
	}

	private static List<String> flickers(ToDoubleFunction<Part> lower) {
		List<String> found = new ArrayList<>();
		for (boolean alongX : new boolean[] {false, true}) {
			// A 13 x 13 frame, paths along one axis and then the other; the towers are three blocks wide.
			QuarryFrameLayout layout = new QuarryFrameLayout(0, 0, 12, 12, 6, alongX, 6, 6);
			for (float bridge = 3.5F; bridge <= 9.5F; bridge += 0.25F) {
				for (float cart = 3.5F; cart <= 9.5F; cart += 0.25F) {
					List<Top> tops = tops(layout, bridge, cart, lower);
					for (int i = 0; i < tops.size(); i++) {
						for (int j = i + 1; j < tops.size(); j++) {
							// The towers and the paths stand still and are not this check's subject.
							if (moves(tops.get(i).part()) && tops.get(i).flickersWith(tops.get(j))
									|| moves(tops.get(j).part()) && tops.get(j).flickersWith(tops.get(i))) {
								found.add(tops.get(i).part() + " and " + tops.get(j).part() + ", bridge " + bridge
										+ ", cart " + cart + ", along X " + alongX);
							}
						}
					}
				}
			}
		}
		return found;
	}

	private static boolean moves(Part part) {
		return part != Part.TOWER && part != Part.PATH;
	}

	private static List<Top> tops(QuarryFrameLayout layout, float bridge, float cart, ToDoubleFunction<Part> lower) {
		List<Top> out = new ArrayList<>();
		for (QuarryFramePlacements.Placement placement : QuarryFramePlacements.of(layout, bridge, cart)) {
			Part part = placement.part();
			float[][] mesh = switch (part) {
				case TOWER -> QuarryGeometry.TOWER;
				case PATH -> QuarryGeometry.PATH;
				case SADDLE -> QuarryGeometry.SADDLE;
				case BRIDGE -> QuarryGeometry.BRIDGE;
				case CART -> QuarryGeometry.CART;
				case DRILL -> new float[0][];
			};
			double cos = Math.cos(Math.toRadians(placement.yaw()));
			double sin = Math.sin(Math.toRadians(placement.yaw()));
			for (float[] row : mesh) {
				if (row[6] != 1.0F || row[10] != 1.0F || row[14] != 1.0F) {
					continue; // a turned cube has no level top
				}
				double minX = Double.MAX_VALUE;
				double maxX = -Double.MAX_VALUE;
				double minZ = Double.MAX_VALUE;
				double maxZ = -Double.MAX_VALUE;
				for (int corner = 0; corner < 4; corner++) {
					double x = row[(corner & 1) * 3] + row[15] - part.localX();
					double z = row[2 + (corner >> 1) * 3] + row[17] - part.localZ();
					double worldX = placement.x() * PIXELS + x * cos + z * sin;
					double worldZ = placement.z() * PIXELS - x * sin + z * cos;
					minX = Math.min(minX, worldX);
					maxX = Math.max(maxX, worldX);
					minZ = Math.min(minZ, worldZ);
					maxZ = Math.max(maxZ, worldZ);
				}
				out.add(new Top(part, row[4] + row[16] - lower.applyAsDouble(part), minX, maxX, minZ, maxZ));
			}
		}
		return out;
	}
}
