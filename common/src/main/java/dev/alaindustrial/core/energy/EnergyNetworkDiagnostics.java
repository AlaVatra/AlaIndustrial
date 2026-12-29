package dev.alaindustrial.core.energy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Read-only introspection view over an {@link EnergyNetwork} — the per-network telemetry that the
 * Network Analyzer (MOD-016 / MOD-047) and tests read. Extracted from {@code EnergyNetwork} so the
 * tick orchestrator + wake-state stays the only concern of the network class itself, and the
 * introspection surface (positions, supply/demand estimates, last-tick telemetry) lives separately.
 *
 * <p>Construct from any {@link EnergyNetwork} and call the accessors; everything is computed live
 * against the network's current state, so the view picks up topology changes the moment they happen.
 *
 * <p>The {@link #producerSupplyEstimate()} and {@link #consumerDemandEstimate()} dry-run helpers
 * live here rather than on the network so a per-frame renderer does not pull a Class-coupling chain
 * through {@code MachineBlockEntity} / {@code EnergyLookup} from the network's hot path (those
 * classes are still referenced here, but only when diagnostics is queried).
 */
public final class EnergyNetworkDiagnostics {
	private final EnergyNetwork network;

	public EnergyNetworkDiagnostics(EnergyNetwork network) {
		this.network = network;
	}

	/** EU actually delivered by the network's most recent tick (0 if never ticked or asleep). */
	public long lastTickMoved() {
		return network.lastTickMoved();
	}

	/** The part of {@link #lastTickMoved()} that went into storage sinks (MOD-665). */
	public long lastTickToStorage() {
		return network.lastTickToStorage();
	}

	/** EU storage sources discharged into the line on the last tick (MOD-665). */
	public long lastTickFromStorage() {
		return network.lastTickFromStorage();
	}

	/** Game time of the network's last tick, {@link Long#MIN_VALUE} if it never ticked (MOD-665). */
	public long lastTickAt() {
		return network.lastTickAt();
	}

	/**
	 * For every cable, the faces through which the network hands EU on to a neighbouring cable, by the
	 * distribution kernel's own rule (MOD-665): the hops of the latest line plan (ADR-049), or, on a line with
	 * nothing planned, outward from the supplying generators (ADR-007). Bit {@code 1 << Direction.ordinal()}.
	 *
	 * <p>The plan, not the fact: a full line, a network asleep, still answer here. The world golden pins it; the
	 * Network Analyzer draws {@link #cableMoveFaces} instead.
	 */
	public Map<BlockPos, Integer> cableFlowFaces() {
		Set<BlockPos> cables = network.cables();
		Map<BlockPos, Integer> out = new LinkedHashMap<>();
		for (BlockPos cable : cables) {
			int mask = 0;
			for (Direction dir : Direction.values()) {
				BlockPos next = cable.relative(dir);
				if (cables.contains(next) && network.handsOn(cable, next)) {
					mask |= 1 << dir.ordinal();
				}
			}
			if (mask != 0) {
				out.put(cable, mask);
			}
		}
		return out;
	}

	/**
	 * For every cable, the faces through which a tick committed at or after game time {@code since} really moved
	 * EU on to a neighbouring cable (MOD-665) — the plan's hops, the stock's, the outward fill, as carried out.
	 * Within the window a hop that turned round counts in its latest direction only. Bit
	 * {@code 1 << Direction.ordinal()}; a cable that moved nothing is absent, so is every cable of a network that
	 * has not ticked since {@code since}.
	 */
	public Map<BlockPos, Integer> cableMoveFaces(long since) {
		Set<BlockPos> cables = network.cables();
		Map<BlockPos, Integer> out = new LinkedHashMap<>();
		for (BlockPos cable : cables) {
			int mask = 0;
			for (Direction dir : Direction.values()) {
				BlockPos next = cable.relative(dir);
				if (cables.contains(next) && network.movedSince(cable, next, since)) {
					mask |= 1 << dir.ordinal();
				}
			}
			if (mask != 0) {
				out.put(cable, mask);
			}
		}
		return out;
	}

	/**
	 * For every producer endpoint, the faces through which a tick committed at or after {@code since} really put
	 * EU into a cable (MOD-665). Not a dry-run extract: the network empties a generator's buffer every tick, and a
	 * reactor outlet is topped up between ticks, so either reads empty whenever it is looked at.
	 */
	public Map<BlockPos, Integer> endpointGaveFaces(long since) {
		Map<BlockPos, Integer> out = new LinkedHashMap<>();
		for (EnergyTopologyCache.Endpoint ep : network.producerEndpoints()) {
			if (network.handedSince(ep.pos(), ep.pos().relative(ep.side()), since)) {
				out.merge(ep.pos(), 1 << ep.side().ordinal(), (a, b) -> a | b);
			}
		}
		return out;
	}

	/**
	 * For every consumer endpoint, the faces through which a tick committed at or after {@code since} really
	 * delivered EU into it (MOD-665) — not a dry-run insert, which says only that it would take some. A cell of a
	 * multiblock counts when its host took EU out of the cable on that face (ADR-027).
	 */
	public Map<BlockPos, Integer> endpointTookFaces(long since) {
		Map<BlockPos, Integer> out = new LinkedHashMap<>();
		for (EnergyTopologyCache.Endpoint ep : network.consumerEndpoints()) {
			if (network.handedSince(ep.pos().relative(ep.side()), ep.host(), since)) {
				out.merge(ep.pos(), 1 << ep.side().ordinal(), (a, b) -> a | b);
			}
		}
		return out;
	}

	/** Did a tick committed at or after {@code since} hand EU out of {@code cable} into the block at {@code host}? */
	public boolean gaveTo(BlockPos cable, BlockPos host, long since) {
		return network.handedSince(cable, host, since);
	}

	/** Did a tick committed at or after {@code since} draw EU out of any energy store of this network? */
	public boolean storeGave(long since) {
		for (EnergyTopologyCache.Endpoint ep : network.producerEndpoints()) {
			if (network.handedSince(ep.pos(), ep.pos().relative(ep.side()), since) && network.isStorageSink(ep.pos())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Producers — generators and stores alike — that put EU into a cable on the network's last tick
	 * (MOD-665). Empty when that tick is also when the network last ran; callers check freshness.
	 */
	public Set<BlockPos> lastTickFed() {
		return network.lastTickFed();
	}

	/** Positions of the network's producer endpoints (read-only introspection, e.g. MOD-016). */
	public List<BlockPos> producerPositions() {
		return network.producerPositions();
	}

	/** Positions of the network's consumer endpoints (read-only introspection, e.g. MOD-016). */
	public List<BlockPos> consumerPositions() {
		return network.consumerPositions();
	}

	/**
	 * Dry-run sum of what producers could extract this instant (no commit) — the network's potential
	 * supply, not what actually moves once consumer demand and the tier packet cap are applied. For
	 * diagnostics only.
	 */
	public long producerSupplyEstimate() {
		return network.producerSupplyEstimate();
	}

	/**
	 * Dry-run sum of what consumers could accept this instant (no commit) — the network's potential
	 * demand. For diagnostics only.
	 */
	public long consumerDemandEstimate() {
		return network.consumerDemandEstimate();
	}
}
