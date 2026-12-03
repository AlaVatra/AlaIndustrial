package dev.alaindustrial.client.render;

import dev.alaindustrial.block.entity.quarry.QuarryFramePlacements.Part;

/**
 * How the moving parts of a formed quarry are drawn off the model's own place, in pixels, so that no two of them show a
 * face in one plane (MOD-1039). Free of Minecraft types: {@code QuarryRideTest} walks the bridge and the cart through
 * every position with these numbers.
 */
final class QuarryRide {

	/**
	 * How far the bridge with its saddles, the cart and the drill ride below the model's own height (owner,
	 * 2026-11-06): the saddle's top lies in the plane of the head's top plate, which reaches a little over the path, so
	 * at the towers the two flickered into each other; two pixels lower the saddle slides under the plate's edge.
	 */
	static final float LOWER = 2.0F;

	/**
	 * How much lower still a saddle rides: its top lies in the plane of the cart's, and a cart at the end of its way
	 * stands over the saddle's reach, where the two plates flickered through each other (owner, 2026-12-01).
	 */
	static final float SADDLE_LOWER = 0.25F;

	/** The saddle's end at the bridge, from its path's centre line: {@link #SADDLE_SQUEEZE} leaves it where it is. */
	static final float SADDLE_BRIDGE_END = -32.0F;

	/**
	 * The saddle is drawn a hair smaller, so its outer side does not lie in the plane of the tower head's beam while
	 * the bridge stands in the path's first cell. About {@link #SADDLE_BRIDGE_END}, so no slit opens to the bridge.
	 */
	static final float SADDLE_SQUEEZE = 0.996F;

	private QuarryRide() {
	}

	/** How far below the model's own height {@code part} is drawn, pixels. */
	static float lower(Part part) {
		return switch (part) {
			case TOWER, PATH -> 0.0F;
			case SADDLE -> LOWER + SADDLE_LOWER;
			case BRIDGE, CART, DRILL -> LOWER;
		};
	}
}
