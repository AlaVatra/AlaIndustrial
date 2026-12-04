package dev.alaindustrial.advancement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** The diesel chain (MOD-261): the datapack names of its steps and the number that defines the second one. */
class DieselMilestoneTest {

	/** @implements MOD-261 — the names the advancement JSON files carry, both ways */
	@Test
	void everyStepRoundTripsThroughItsDatapackName() {
		for (DieselMilestone milestone : DieselMilestone.values()) {
			assertEquals(milestone, DieselMilestone.byId(milestone.id()), milestone.name());
		}
		assertEquals("first_fuel", DieselMilestone.FIRST_FUEL.id());
		assertEquals("fuel_million", DieselMilestone.FUEL_MILLION.id());
		assertNull(DieselMilestone.byId("First_Fuel"), "a misspelt name matches nothing");
	}

	/** @implements MOD-261 — a million EU from liquid fuel, like the geothermal chain's lava million */
	@Test
	void millionIsTheGeothermalMillion() {
		assertEquals(1_000_000L, DieselMilestone.FUEL_MILLION_EU);
		assertEquals(GeothermalMilestone.LAVA_MILLION_EU, DieselMilestone.FUEL_MILLION_EU);
	}
}
