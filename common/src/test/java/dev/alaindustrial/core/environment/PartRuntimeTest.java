package dev.alaindustrial.core.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.alaindustrial.core.machine.ComponentTier;
import org.junit.jupiter.api.Test;

/** How long a wearing part lasts (MOD-1010). */
class PartRuntimeTest {

	@Test
	void everyWheelGradeLastsItsLifeInEuOverTheRate() {
		for (ComponentTier tier : new ComponentTier[] {ComponentTier.WATER_MILL_WHEEL,
				ComponentTier.WATER_MILL_WHEEL_REINFORCED, ComponentTier.WATER_MILL_WHEEL_ADVANCED}) {
			for (int rate = 1; rate <= 6; rate++) {
				long life = (long) tier.maxDamage() * tier.euPerDamage();
				assertEquals(life / rate,
						PartRuntime.readout(0, tier.maxDamage(), tier.euPerDamage(), rate).ticksLeft(),
						tier + " at " + rate);
			}
		}
	}

	@Test
	void aStoppedMillHasNoSpanAndStillSaysTheWear() {
		assertEquals(new PartRuntime.Readout(PartRuntime.STOPPED, 60), PartRuntime.readout(600, 1000, 320, 0));
	}

	@Test
	void theWearIsAShareOfTheWhole() {
		assertEquals(0, PartRuntime.readout(9, 1000, 320, 4).wornPercent());
		assertEquals(50, PartRuntime.readout(500, 1000, 320, 4).wornPercent());
		assertEquals(99, PartRuntime.readout(999, 1000, 320, 4).wornPercent());
		assertEquals(100, PartRuntime.readout(1200, 1000, 320, 4).wornPercent());
		assertEquals(0, PartRuntime.readout(1200, 1000, 320, 4).ticksLeft());
	}

	@Test
	void daysAreReadAtAGlance() {
		assertEquals(1, PartRuntime.dayTenths(0));
		assertEquals(15, PartRuntime.dayTenths(36_000));
		assertEquals(33, PartRuntime.dayTenths(80_000));
		assertEquals(99, PartRuntime.dayTenths(237_600));
		assertEquals(100, PartRuntime.dayTenths(240_000));
		assertEquals(300, PartRuntime.dayTenths(720_000));
	}
}
