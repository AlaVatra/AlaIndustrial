package dev.alaindustrial.core.environment;

/**
 * The three liquid fuels a diesel generator burns (MOD-261), and what each one is worth. No Minecraft imports, so
 * the L1 lane pins the numbers and the soot rule; which fluid is which fuel is decided by its conventional tag in
 * the block entity ({@code c:diesel}, {@code c:fuel_oil}, {@code c:biofuel}), so another mod's fuel burns at the
 * price of ours.
 *
 * <p>All three burn {@link GeneratorConfig#dieselGeneratorBurnTicks} ticks on a bucket (1 mB a tick by default);
 * they differ in output and in soot. Lava is none of them: it has its own generator.
 */
public enum LiquidFuel {
	/** Diesel: the light fraction of the distillation column, a copper cable's worth of output. */
	DIESEL,
	/** Fuel oil: the heavy residue, half the output of diesel and twice the soot. */
	FUEL_OIL,
	/** Biofuel from the fermenter barrel. */
	BIOFUEL;

	/** Millibuckets in one bucket. */
	private static final long MB_PER_BUCKET = 1000L;

	/** Output in EU/t while this fuel burns, before the global multiplier. */
	public int euPerTick() {
		return switch (this) {
			case DIESEL -> GeneratorConfig.dieselEuPerTick;
			case FUEL_OIL -> GeneratorConfig.fuelOilEuPerTick;
			case BIOFUEL -> GeneratorConfig.biofuelEuPerTick;
		};
	}

	/** Buckets of this fuel burnt per soot left behind, at least 1. */
	public int bucketsPerSoot() {
		int buckets = switch (this) {
			case DIESEL -> GeneratorConfig.dieselBucketsPerSoot;
			case FUEL_OIL -> GeneratorConfig.fuelOilBucketsPerSoot;
			case BIOFUEL -> GeneratorConfig.biofuelBucketsPerSoot;
		};
		return Math.max(1, buckets);
	}

	/** Burn ticks one bucket of any fuel gives, at least 1. */
	public static int burnTicksPerBucket() {
		return Math.max(1, GeneratorConfig.dieselGeneratorBurnTicks);
	}

	/** EU one bucket of this fuel gives before the global multiplier: output times the ticks a bucket lasts. */
	public long euPerBucket() {
		return (long) euPerTick() * burnTicksPerBucket();
	}

	/**
	 * Millibuckets used up by one burn tick (MOD-261). A bucket is {@code 1000} mB burnt over {@code ticksPerBucket}
	 * ticks, which is rarely a whole number of mB a tick, so the burner keeps a debt below one tick's share: every
	 * tick adds {@code 1000} to {@code debt} (counted in {@code 1 / ticksPerBucket} mB) and pays one mB for each
	 * whole {@code ticksPerBucket} of it. With the default 1000 ticks each tick pays exactly 1 mB.
	 *
	 * @return the mB to drain this tick and the debt left over, both never negative
	 */
	public static Payment payTick(long debt, int ticksPerBucket) {
		int perBucket = Math.max(1, ticksPerBucket);
		long owed = Math.max(0L, debt) + MB_PER_BUCKET;
		return new Payment(owed / perBucket, owed % perBucket);
	}

	/** What one burn tick costs: {@code mb} to drain now, {@code debt} carried to the next tick. */
	public record Payment(long mb, long debt) {
	}
}
