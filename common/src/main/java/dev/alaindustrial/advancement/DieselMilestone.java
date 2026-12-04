package dev.alaindustrial.advancement;

import org.jspecify.annotations.Nullable;

/**
 * The steps of the diesel advancement chain that the generator raises (MOD-261), and the number that defines one.
 *
 * <p>Minecraft-free on purpose, like {@link GeothermalMilestone}: the datapack names and the threshold are pinned on
 * the L1 lane. The trigger that carries these values is {@link DieselMilestoneTrigger}. The names are datapack
 * surface: they appear verbatim in {@code data/alaindustrial/advancement/*.json}.
 */
public enum DieselMilestone {
	/** A diesel generator owned by the player made EU from liquid fuel for the first time. */
	FIRST_FUEL("first_fuel"),
	/** The player's diesel generators together put {@link #FUEL_MILLION_EU} EU into their buffers. */
	FUEL_MILLION("fuel_million");

	/** EU from liquid fuel the second step asks for, the geothermal chain's million. */
	public static final long FUEL_MILLION_EU = 1_000_000L;

	private final String id;

	DieselMilestone(String id) {
		this.id = id;
	}

	/** The name written in the datapack. */
	public String id() {
		return id;
	}

	/** The step with this datapack name, or {@code null} for a name no version ever wrote. */
	@Nullable
	public static DieselMilestone byId(String id) {
		for (DieselMilestone milestone : values()) {
			if (milestone.id.equals(id)) {
				return milestone;
			}
		}
		return null;
	}
}
