package dev.alaindustrial.advancement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The deeds of the Engineer's Journal (MOD-1048): their datapack names. */
class JournalMilestoneTest {

	/** @implements MOD-1048 the names the advancement JSON files carry, both ways and in full */
	@Test
	void everyDeedRoundTripsThroughItsDatapackName() {
		for (JournalMilestone milestone : JournalMilestone.values()) {
			assertEquals(milestone, JournalMilestone.byId(milestone.id()), milestone.name());
		}
		assertEquals(List.of("free_power", "cable_power", "wrench_work", "night_shift", "ore_crushed", "alloy_smelted",
				"rubber_vulcanized", "mv_storage_charged", "assembler_worked"),
				Arrays.stream(JournalMilestone.values()).map(JournalMilestone::id).toList());
		assertNull(JournalMilestone.byId("Free_Power"), "a misspelt name matches nothing");
	}
}
