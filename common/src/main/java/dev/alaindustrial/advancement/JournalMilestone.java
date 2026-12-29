package dev.alaindustrial.advancement;

import org.jspecify.annotations.Nullable;

/**
 * The deeds of the Engineer's Journal that no vanilla trigger can see (MOD-1048): what a machine did, rather than what
 * lies in the player's inventory.
 *
 * <p>Minecraft-free on purpose, like {@link DieselMilestone}: the datapack names are pinned on the L1 lane. The trigger
 * that carries these values is {@link JournalMilestoneTrigger}. The names are datapack surface: they appear verbatim in
 * {@code data/alaindustrial/advancement/*.json}.
 */
public enum JournalMilestone {
	/** A water mill, wind mill or mob wheel of the player put EU into its buffer. */
	FREE_POWER("free_power"),
	/** A machine of the player received EU from a cable. */
	CABLE_POWER("cable_power"),
	/** The player took a block of the mod apart with a wrench. */
	WRENCH_WORK("wrench_work"),
	/** A machine of the player finished an operation in the dark while a store was feeding it. */
	NIGHT_SHIFT("night_shift"),
	/** The player's macerator crushed an ore or a raw metal. */
	ORE_CRUSHED("ore_crushed"),
	/** The player's alloy smelter made an ingot. */
	ALLOY_SMELTED("alloy_smelted"),
	/** The player's vulcanizer made rubber. */
	RUBBER_VULCANIZED("rubber_vulcanized"),
	/** A placed MV energy storage of the player holds EU. */
	MV_STORAGE_CHARGED("mv_storage_charged"),
	/** The player's assembler finished a craft. */
	ASSEMBLER_WORKED("assembler_worked");

	private final String id;

	JournalMilestone(String id) {
		this.id = id;
	}

	/** The name written in the datapack. */
	public String id() {
		return id;
	}

	/** The deed with this datapack name, or {@code null} for a name no version ever wrote. */
	@Nullable
	public static JournalMilestone byId(String id) {
		for (JournalMilestone milestone : values()) {
			if (milestone.id.equals(id)) {
				return milestone;
			}
		}
		return null;
	}
}
