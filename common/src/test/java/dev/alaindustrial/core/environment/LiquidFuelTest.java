package dev.alaindustrial.core.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * L1 coverage for {@link LiquidFuel}: the three fuels of the diesel generator, their default price and soot, and the
 * per-tick payment that turns "ticks per bucket" into whole millibuckets (MOD-261).
 */
class LiquidFuelTest {

	/** @implements MOD-261 — the owner's numbers: 12 / 6 / 8 EU/t, 1000 ticks a bucket, soot every 4 / 2 / 4 buckets */
	@Test
	void defaultsAreTheOwnersNumbers() {
		assertEquals(12, LiquidFuel.DIESEL.euPerTick());
		assertEquals(6, LiquidFuel.FUEL_OIL.euPerTick());
		assertEquals(8, LiquidFuel.BIOFUEL.euPerTick());
		assertEquals(1000, LiquidFuel.burnTicksPerBucket());
		assertEquals(12_000L, LiquidFuel.DIESEL.euPerBucket());
		assertEquals(6_000L, LiquidFuel.FUEL_OIL.euPerBucket());
		assertEquals(8_000L, LiquidFuel.BIOFUEL.euPerBucket());
		assertEquals(4, LiquidFuel.DIESEL.bucketsPerSoot());
		assertEquals(2, LiquidFuel.FUEL_OIL.bucketsPerSoot());
		assertEquals(4, LiquidFuel.BIOFUEL.bucketsPerSoot());
	}

	/** @implements MOD-261 — diesel is worth the most, fuel oil the least */
	@Test
	void dieselBeatsBiofuelBeatsFuelOil() {
		assertTrue(LiquidFuel.DIESEL.euPerTick() > LiquidFuel.BIOFUEL.euPerTick());
		assertTrue(LiquidFuel.BIOFUEL.euPerTick() > LiquidFuel.FUEL_OIL.euPerTick());
	}

	/** @implements MOD-261 — at the default 1000 ticks a bucket every tick pays exactly 1 mB and owes nothing */
	@Test
	void defaultTickPaysOneMillibucket() {
		LiquidFuel.Payment pay = LiquidFuel.payTick(0L, 1000);
		assertEquals(1L, pay.mb());
		assertEquals(0L, pay.debt());
	}

	/** @implements MOD-261 — whatever the ticks per bucket, a bucket's worth of ticks pays exactly one bucket */
	@Test
	void aBucketOfTicksPaysExactlyOneBucket() {
		for (int ticks : new int[] {1, 7, 333, 999, 1000, 1001, 1500, 4000}) {
			long debt = 0L;
			long paid = 0L;
			for (int i = 0; i < ticks; i++) {
				LiquidFuel.Payment pay = LiquidFuel.payTick(debt, ticks);
				assertTrue(pay.mb() >= 0L && pay.debt() >= 0L && pay.debt() < ticks, "ticks=" + ticks);
				paid += pay.mb();
				debt = pay.debt();
			}
			assertEquals(1000L, paid, "ticks=" + ticks);
			assertEquals(0L, debt, "ticks=" + ticks);
		}
	}

	/** @implements MOD-261 — a slower burn pays nothing on some ticks and keeps the remainder as debt */
	@Test
	void slowBurnCarriesTheDebt() {
		LiquidFuel.Payment first = LiquidFuel.payTick(0L, 1500);
		assertEquals(0L, first.mb());
		assertEquals(1000L, first.debt());
		LiquidFuel.Payment second = LiquidFuel.payTick(first.debt(), 1500);
		assertEquals(1L, second.mb());
		assertEquals(500L, second.debt());
	}

	/** @implements MOD-261 — a broken knob of zero ticks or a negative debt cannot divide by zero or refund fuel */
	@Test
	void brokenInputsStaySafe() {
		LiquidFuel.Payment zero = LiquidFuel.payTick(0L, 0);
		assertEquals(1000L, zero.mb(), "zero ticks per bucket reads as one tick: the whole bucket at once");
		LiquidFuel.Payment negative = LiquidFuel.payTick(-50L, 1000);
		assertEquals(1L, negative.mb());
		assertEquals(0L, negative.debt());
	}
}
