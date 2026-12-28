package dev.alaindustrial.core.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The arithmetic of {@link IntakeMeter} (MOD-1016): last tick, average, total, gaps and the long range. */
class IntakeMeterTest {

	private final IntakeMeter meter = new IntakeMeter();

	@Test
	void aFreshMeterReadsNothing() {
		assertEquals(0L, meter.lastTick());
		assertEquals(0L, meter.average());
		assertEquals(0L, meter.total());
		assertFalse(meter.isActive());
	}

	@Test
	void theAverageOfAFreshMeterIsTheRateAtOnce() {
		meter.close(512L, 1L);
		meter.close(512L, 1L);
		assertEquals(512L, meter.lastTick());
		assertEquals(512L, meter.average());
		assertEquals(1024L, meter.total());
		assertTrue(meter.isActive());
	}

	@Test
	void theAverageForgetsTicksOlderThanTheWindow() {
		meter.close(100_000L, 1L);
		for (int i = 0; i < IntakeMeter.WINDOW_TICKS; i++) {
			meter.close(10L, 1L);
		}
		assertEquals(10L, meter.average());
		assertEquals(100_000L + 10L * IntakeMeter.WINDOW_TICKS, meter.total());
	}

	@Test
	void theAverageRoundsToTheNearest() {
		meter.close(1L, 1L);
		meter.close(2L, 1L);
		assertEquals(2L, meter.average());
		meter.close(0L, 1L);
		meter.close(0L, 1L);
		assertEquals(1L, meter.average());
	}

	@Test
	void sleptTicksCountAsZeros() {
		meter.close(400L, 4L);
		assertEquals(0L, meter.lastTick());
		assertEquals(100L, meter.average());
		assertEquals(400L, meter.total());
		assertTrue(meter.isActive());
	}

	@Test
	void aWholeWindowOfSleepClearsTheRatesAndKeepsTheTotal() {
		meter.close(400L, IntakeMeter.WINDOW_TICKS);
		assertTrue(meter.isActive());
		meter.close(0L, 1L);
		assertFalse(meter.isActive());
		meter.close(400L, Long.MAX_VALUE);
		assertFalse(meter.isActive());
		assertEquals(0L, meter.average());
		assertEquals(800L, meter.total());
	}

	@Test
	void theTotalPassesIntAndStopsAtTheEndOfLong() {
		meter.close(3_000_000_000L, 1L);
		meter.close(3_000_000_000L, 1L);
		assertEquals(6_000_000_000L, meter.total());
		assertEquals(3_000_000_000L, meter.average());
		meter.addToTotal(Long.MAX_VALUE - 1L);
		assertEquals(Long.MAX_VALUE, meter.total());
	}

	@Test
	void resetClearsOnlyTheTotal() {
		meter.close(50L, 1L);
		meter.resetTotal();
		assertEquals(0L, meter.total());
		assertEquals(50L, meter.average());
		assertEquals(50L, meter.lastTick());
	}

	@Test
	void restoreKeepsTheSavedTotalAndForgetsTheRates() {
		meter.close(50L, 1L);
		meter.restore(9_000_000_000L);
		assertEquals(9_000_000_000L, meter.total());
		assertEquals(0L, meter.lastTick());
		assertEquals(0L, meter.average());
		assertFalse(meter.isActive());
		meter.close(7L, 1L);
		assertEquals(7L, meter.average());
		meter.restore(-1L);
		assertEquals(0L, meter.total());
	}

	@Test
	void aNegativeIntakeCountsAsNothing() {
		meter.close(-5L, 0L);
		assertEquals(0L, meter.total());
		assertEquals(0L, meter.average());
		assertFalse(meter.isActive());
	}
}
