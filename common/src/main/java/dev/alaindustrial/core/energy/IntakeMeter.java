package dev.alaindustrial.core.energy;

import java.util.Arrays;

/**
 * Measures what a consumer took in, one closed game tick at a time (MOD-1016): the EU of the last tick, the
 * average over the last {@link #WINDOW_TICKS} and the running total. Minecraft-free, for the L1 lane.
 *
 * <p>The owner closes a tick once its intake is final; ticks it slept through are closed as zeros in the same
 * call. The average divides by the ticks measured so far until the window is full, so a fresh block shows its
 * true rate at once instead of climbing to it for five seconds.
 */
public final class IntakeMeter {

	/** Length of the average, in ticks: five seconds. */
	public static final int WINDOW_TICKS = 100;

	private final long[] window = new long[WINDOW_TICKS];
	private int next;
	private int measured;
	/** Sum of {@link #window}, kept in step so a read costs nothing. */
	private long windowSum;
	private long lastTick;
	private long total;

	/**
	 * Close {@code ticks} game ticks: the first took {@code eu}, the ones after it nothing.
	 *
	 * @param eu    EU taken in during the first of them; negative counts as nothing
	 * @param ticks how many ticks passed; less than one counts as one
	 */
	public void close(long eu, long ticks) {
		long taken = Math.max(0L, eu);
		push(taken);
		// Zeros past a whole window change nothing more.
		long idle = Math.min(WINDOW_TICKS, ticks - 1);
		for (long i = 0; i < idle; i++) {
			push(0L);
		}
		addToTotal(taken);
	}

	private void push(long eu) {
		windowSum += eu - window[next];
		window[next] = eu;
		next = (next + 1) % WINDOW_TICKS;
		measured = Math.min(WINDOW_TICKS, measured + 1);
		lastTick = eu;
	}

	/** EU of the last closed tick. */
	public long lastTick() {
		return lastTick;
	}

	/** Average EU per tick over the window, rounded to the nearest. */
	public long average() {
		return measured == 0 ? 0L : (windowSum + measured / 2) / measured;
	}

	/** Whether anything came in during the window. */
	public boolean isActive() {
		return windowSum > 0;
	}

	/** EU taken in since the last {@link #resetTotal()}; stops at {@link Long#MAX_VALUE} instead of wrapping. */
	public long total() {
		return total;
	}

	/** Add {@code eu} to the total only: energy counted before a save, not part of any measured tick. */
	public void addToTotal(long eu) {
		long added = Math.max(0L, eu);
		total = total > Long.MAX_VALUE - added ? Long.MAX_VALUE : total + added;
	}

	/** Start the total from zero; the rates keep measuring. */
	public void resetTotal() {
		total = 0L;
	}

	/** Put back a saved total; the rates start from nothing. */
	public void restore(long savedTotal) {
		Arrays.fill(window, 0L);
		next = 0;
		measured = 0;
		windowSum = 0L;
		lastTick = 0L;
		total = Math.max(0L, savedTotal);
	}
}
