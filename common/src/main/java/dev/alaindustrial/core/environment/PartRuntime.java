package dev.alaindustrial.core.environment;

import org.jspecify.annotations.Nullable;

/**
 * How long a generator's wearing part (the water wheel, MOD-1010) lasts at its present rate, and how worn it is. The
 * counterpart of {@link FuelRuntime} for a part that is spent by production rather than by the line's draw. No
 * Minecraft imports, so the L1 lane pins the rule.
 */
public final class PartRuntime {

	/** {@link Readout#ticksLeft}: the generator makes nothing now, so the part does not wear and has no span. */
	public static final long STOPPED = -1L;

	/** Game ticks in one day of the game. */
	private static final long TICKS_PER_DAY = 24_000L;

	private PartRuntime() {
	}

	/** The span in ticks at the present rate, or {@link #STOPPED}, and the share already spent, 0 to 100. */
	public record Readout(long ticksLeft, int wornPercent) {
	}

	/** A block that answers {@link Readout}; {@code null} while it measures nothing or holds no part. */
	public interface Source {
		@Nullable
		Readout partReadout();
	}

	/**
	 * The readout of a part.
	 *
	 * @param damage durability points already spent
	 * @param maxDamage the part's durability
	 * @param euPerDamage EU of production one point lasts
	 * @param euPerTick what the generator makes now, before the global multiplier, as the wear itself counts it
	 */
	public static Readout readout(int damage, int maxDamage, int euPerDamage, int euPerTick) {
		long left = Math.max(0, maxDamage - damage);
		int worn = maxDamage <= 0 ? 0 : (int) Math.min(100L, Math.max(0L, damage) * 100L / maxDamage);
		long ticks = euPerTick <= 0 ? STOPPED : left * Math.max(1, euPerDamage) / euPerTick;
		return new Readout(ticks, worn);
	}

	/**
	 * A span in game days, counted in tenths: to a tenth below ten days, to a whole day from there, and never zero
	 * for a part that still turns. 36 000 ticks are 15 tenths.
	 */
	public static long dayTenths(long ticks) {
		long tenths = Math.max(1L, Math.round(Math.max(0L, ticks) * 10.0 / TICKS_PER_DAY));
		return tenths < 100L ? tenths : Math.round(tenths / 10.0) * 10L;
	}
}
