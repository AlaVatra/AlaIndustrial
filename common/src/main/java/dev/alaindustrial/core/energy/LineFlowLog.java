package dev.alaindustrial.core.energy;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * What a line actually moved (MOD-665): the hops from cable to cable, the feeds of a generator or a store into a
 * cable and the draws of a receiver out of one — recorded as the kernel carries a tick out, and stamped with the
 * game time only once that tick has committed. The Network Analyzer draws its sparks from it, never from the plan:
 * a line that moved nothing — full, a panel at night, a generator without fuel, a network asleep — shows no flow,
 * and a store discharging at night is the source it really is.
 *
 * <p>Observation only: nothing in the kernel reads it back. A hop recorded in a tick that rolled back is dropped by
 * the next {@link #begin}, unstamped. Minecraft-free.
 *
 * @param <P> the position type of a cable or an endpoint
 */
final class LineFlowLog<P> {

	/** How long a stamped endpoint hand is kept: well past any window a reader asks about. */
	private static final long KEEP_TICKS = 200L;

	/** EU went from {@code from} to {@code to}: a source cell into a cable, or a cable into a receiver's host. */
	record Hand<P>(P from, P to) {
	}

	private boolean[] hopped = new boolean[0];
	private int[] hoppedList = new int[0];
	private int hoppedCount;
	/** Per cable edge, the game time of the last committed tick that moved EU along it. */
	private long[] hopSeenAt = new long[0];
	/** Per cable edge, the edge back; from the planner's index. */
	private int[] reverse = new int[0];
	private final Set<Hand<P>> ends = new LinkedHashSet<>();
	private final Map<Hand<P>, Long> endSeenAt = new LinkedHashMap<>();

	/** The cable graph was renumbered: what the old edges moved no longer names an edge. */
	void resize(int edges, int[] reverse) {
		hopped = new boolean[edges];
		hoppedList = new int[edges];
		hoppedCount = 0;
		hopSeenAt = new long[edges];
		Arrays.fill(hopSeenAt, Long.MIN_VALUE);
		this.reverse = reverse;
	}

	/** A tick begins: forget what the last one recorded and never stamped. */
	void begin() {
		for (int k = 0; k < hoppedCount; k++) {
			hopped[hoppedList[k]] = false;
		}
		hoppedCount = 0;
		ends.clear();
	}

	/** {@code amount} EU moved along cable edge {@code edge} this tick; nothing moved, nothing recorded. */
	void hop(int edge, long amount) {
		if (amount > 0 && !hopped[edge]) {
			hopped[edge] = true;
			hoppedList[hoppedCount++] = edge;
		}
	}

	/** EU went from {@code from} to {@code to} this tick (an endpoint and a cable, either way round). */
	void hand(P from, P to) {
		ends.add(new Hand<>(from, to));
	}

	/** The tick committed at game time {@code now}: what it recorded becomes what the line did. */
	void stamp(long now) {
		for (int k = 0; k < hoppedCount; k++) {
			hopSeenAt[hoppedList[k]] = now;
		}
		for (Hand<P> h : ends) {
			endSeenAt.put(h, now);
		}
		if (endSeenAt.size() > 2 * ends.size() + 64) {
			endSeenAt.values().removeIf(t -> t < now - KEEP_TICKS);
		}
	}

	/**
	 * Did a committed tick at or after {@code since} move EU along {@code edge}, and not more recently the other
	 * way? Within the window a hop that turned round shows its latest direction only.
	 */
	boolean hopSince(int edge, long since) {
		if (edge < 0 || edge >= hopSeenAt.length) {
			return false;
		}
		long t = hopSeenAt[edge];
		return t != Long.MIN_VALUE && t >= since && t >= hopSeenAt[reverse[edge]];
	}

	/** Did a committed tick at or after {@code since} hand EU from {@code from} to {@code to}? */
	boolean handSince(P from, P to, long since) {
		Long t = endSeenAt.get(new Hand<>(from, to));
		return t != null && t >= since;
	}
}
