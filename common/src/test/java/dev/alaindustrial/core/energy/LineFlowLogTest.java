package dev.alaindustrial.core.energy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/**
 * L1 tests for {@link LineFlowLog} (MOD-665): the Network Analyzer draws what the line really moved in committed
 * ticks, not what the plan says. Each case is one the analyzer used to get wrong while it read
 * {@link LinePlanner#handsOn}: a full line still "flowing" outward from the generator (N1), a store discharging at
 * night drawn as if the panels fed the line (N2), a machine that refused its energy drawn as taking it (N4).
 *
 * @implements MOD-665-N1 — a line that moves nothing shows no flow
 * @implements MOD-665-N2 — the stock's hops show the way the energy really goes
 * @implements MOD-665-N4 — a receiver counts as taking only when EU went into it
 */
class LineFlowLogTest {

	record Cell(int x, int y, int z) {
	}

	private static UnaryOperator<Cell> step(int dx, int dy, int dz) {
		return c -> new Cell(c.x() + dx, c.y() + dy, c.z() + dz);
	}

	/** Down, up, north, south, west, east — the network's face order. */
	private static final List<UnaryOperator<Cell>> GRID = List.of(step(0, -1, 0), step(0, 1, 0), step(0, 0, -1),
			step(0, 0, 1), step(-1, 0, 0), step(1, 0, 0));

	private final EnergyPort.Txn txn = participant -> {
	};

	private static final class StubPort implements EnergyPort {
		final long capacity;
		long amount;
		final boolean extractable;

		StubPort(long capacity, long amount, boolean extractable) {
			this.capacity = capacity;
			this.amount = amount;
			this.extractable = extractable;
		}

		@Override
		public long insert(long maxAmount, EnergyPort.Txn txn) {
			if (extractable) {
				return 0;
			}
			long moved = Math.min(Math.max(0, capacity - amount), maxAmount);
			amount += moved;
			return moved;
		}

		@Override
		public long extract(long maxAmount, EnergyPort.Txn txn) {
			if (!extractable) {
				return 0;
			}
			long moved = Math.min(amount, maxAmount);
			amount -= moved;
			return moved;
		}

		@Override
		public long getAmount() {
			return amount;
		}

		@Override
		public long getCapacity() {
			return capacity;
		}

		@Override
		public boolean supportsInsertion() {
			return !extractable;
		}

		@Override
		public boolean supportsExtraction() {
			return extractable;
		}
	}

	private static Cell at(int x, int y, int z) {
		return new Cell(x, y, z);
	}

	/** A row of cables along x from 0, each with its distance from the generators. */
	private static final class Line {
		final Set<Cell> cables = new LinkedHashSet<>();
		final Map<Cell, EnergyBuffer> buffers = new HashMap<>();
		final Map<Cell, Integer> producerDistance = new HashMap<>();
		final LinePlanner<Cell> planner = new LinePlanner<>();
		final List<Cell> list = new ArrayList<>();

		Line cable(int x, int producerDistance, long fill) {
			Cell p = at(x, 0, 0);
			cables.add(p);
			list.add(p);
			EnergyBuffer b = new EnergyBuffer(100, 100, 100, () -> {
			});
			b.setAmountUntracked(fill);
			buffers.put(p, b);
			this.producerDistance.put(p, producerDistance);
			return this;
		}

		EnergyLineDistributor<Cell> distributor() {
			return new EnergyLineDistributor<>(new LineView<>(GRID, cables::contains, buffers::get, pos -> 1,
					producerDistance::get, list, (p, f) -> true, (p, f) -> true, planner));
		}
	}

	private void tick(Line line, List<EnergyLineDistributor.LiveConsumer<Cell>> machines,
			List<EnergyLineDistributor.LiveProducer<Cell>> generators) {
		line.distributor().distribute(machines, List.of(), List.of(), 0L, generators, 32, 0.0, txn, 0);
	}

	private static List<EnergyLineDistributor.LiveProducer<Cell>> generatorWest() {
		return List.of(new EnergyLineDistributor.LiveProducer<>(at(-1, 0, 0), new StubPort(10_000, 10_000, true)));
	}

	/** N1: a full line, a generator with output and nobody to take it — the plan points outward, nothing moves. */
	@Test
	void aFullLineShowsNoFlowThoughThePlanPointsOutward() {
		Line line = new Line().cable(0, 1, 100).cable(1, 2, 100);

		tick(line, List.of(), generatorWest());
		line.planner.log().stamp(100L);

		assertTrue(line.planner.handsOn(at(0, 0, 0), at(1, 0, 0)),
				"precondition: with nothing planned the plan's view points outward from the generator");
		assertFalse(line.planner.movedSince(at(0, 0, 0), at(1, 0, 0), 80L), "a full line moved nothing");
		assertFalse(line.planner.log().handSince(at(-1, 0, 0), at(0, 0, 0), 80L), "the generator put nothing in");
	}

	/** A line that does fill shows the hops it really made, one cable a tick, and the generator's feed. */
	@Test
	void aFillingLineShowsTheHopsItReallyMade() {
		Line line = new Line().cable(0, 1, 0).cable(1, 2, 0);

		tick(line, List.of(), generatorWest());
		line.planner.log().stamp(1L);
		assertTrue(line.planner.log().handSince(at(-1, 0, 0), at(0, 0, 0), 1L), "the generator fed the first cable");
		assertFalse(line.planner.movedSince(at(0, 0, 0), at(1, 0, 0), 0L), "nothing reached the second cable yet");

		tick(line, List.of(), generatorWest());
		line.planner.log().stamp(2L);
		assertTrue(line.planner.movedSince(at(0, 0, 0), at(1, 0, 0), 2L), "the second tick moved a hop outward");
		assertFalse(line.planner.movedSince(at(1, 0, 0), at(0, 0, 0), 0L), "and none back");
	}

	/**
	 * N2: no generator gives (a panel at night) and the energy is stock in the cables, going to a machine. The
	 * generators' distances point away from the machine; the stock really goes toward it.
	 */
	@Test
	void theStockShowsTheWayTheEnergyReallyGoes() {
		Line line = new Line().cable(0, 3, 50).cable(1, 2, 0).cable(2, 1, 0);
		Cell machinePos = at(2, 1, 0);
		List<EnergyLineDistributor.LiveConsumer<Cell>> machine = List.of(
				new EnergyLineDistributor.LiveConsumer<>(machinePos, new StubPort(1000, 0, false), 1000, 32));

		tick(line, machine, List.of());
		line.planner.log().stamp(10L);

		assertTrue(line.planner.handsOn(at(1, 0, 0), at(0, 0, 0)),
				"precondition: the plan's view runs from the panel's end, away from the stock");
		assertTrue(line.planner.movedSince(at(0, 0, 0), at(1, 0, 0), 10L), "the stock moved toward the machine");
		assertFalse(line.planner.movedSince(at(1, 0, 0), at(0, 0, 0), 10L), "nothing moved toward the stock");
	}

	/** N4: a receiver that drew and refused it all took nothing; one that took EU in is recorded with its cable. */
	@Test
	void aReceiverTakesOnlyWhatGoesIntoIt() {
		Line full = new Line().cable(0, 1, 50);
		Cell pos = at(0, 1, 0);
		// The room it reported is stale: the port is full by the time the tick delivers.
		tick(full, List.of(new EnergyLineDistributor.LiveConsumer<>(pos, new StubPort(100, 100, false), 1000, 32)),
				List.of());
		full.planner.log().stamp(5L);
		assertFalse(full.planner.log().handSince(at(0, 0, 0), pos, 0L), "a full machine refused, it took nothing");

		Line open = new Line().cable(0, 1, 50);
		tick(open, List.of(new EnergyLineDistributor.LiveConsumer<>(pos, new StubPort(100, 0, false), 1000, 32)),
				List.of());
		open.planner.log().stamp(5L);
		assertTrue(open.planner.log().handSince(at(0, 0, 0), pos, 5L), "a machine with room took EU from its cable");
	}

	/** A tick that never committed (no stamp) is forgotten by the next one: only what the line did counts. */
	@Test
	void onlyACommittedTickIsStamped() {
		Line line = new Line().cable(0, 1, 0).cable(1, 2, 0);
		tick(line, List.of(), generatorWest());
		line.planner.log().stamp(1L);

		tick(line, List.of(), generatorWest()); // rolled back: never stamped
		assertFalse(line.planner.movedSince(at(0, 0, 0), at(1, 0, 0), 0L), "an unstamped hop is not a fact");
	}

	/** The window: a hop older than {@code since} is gone; a hop that turned round shows its latest way only. */
	@Test
	void anOldHopIsGoneAndATurnedHopShowsItsLatestWay() {
		LineFlowLog<Cell> log = new LineFlowLog<>();
		log.resize(2, new int[] {1, 0});
		log.begin();
		log.hop(0, 1L);
		log.stamp(5L);
		assertTrue(log.hopSince(0, 5L));
		assertFalse(log.hopSince(0, 6L), "older than the window");

		log.begin();
		log.hop(1, 1L);
		log.stamp(7L);
		assertFalse(log.hopSince(0, 0L), "turned round since");
		assertTrue(log.hopSince(1, 0L));
	}
}
