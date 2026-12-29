package dev.alaindustrial.block.entity.machine;

import dev.alaindustrial.advancement.JournalMilestone;
import dev.alaindustrial.block.entity.MachineBlockEntity;
import dev.alaindustrial.core.energy.EnergyNetwork;
import dev.alaindustrial.core.energy.NetworkManager;
import dev.alaindustrial.registry.ModCriteria;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Where a machine's EU came from, for the two deeds of the Engineer's Journal that ask (MOD-1048): "power reached a
 * machine by cable" and "a machine worked at night on stored power".
 *
 * <p>One component of the machine base (ADR-042). It asks the energy network's own log of hands, and only while the
 * owner still lacks the advancement ({@code JournalMilestoneTrigger}); nothing here is saved.
 */
public final class JournalPower {

	/** How many ticks back a hand of the network still counts as feeding the machine now. */
	private static final int RECENT_TICKS = 20;

	private boolean delivered;

	/** A transaction changed the machine's buffer; the network's log names the giver only after it, so look later. */
	public void bufferChanged() {
		delivered = true;
	}

	/** Before the machine's tick: credit the owner when a cable was what fed it. A store is not a machine. */
	public void beforeTick(MachineBlockEntity machine) {
		if (!delivered) {
			return;
		}
		delivered = false;
		if (machine.getLevel() instanceof ServerLevel level && !machine.isEnergyStorageSink()) {
			ModCriteria.fireJournalMilestone(level, machine.getOwner(), JournalMilestone.CABLE_POWER,
					() -> fedByCable(level, machine.getBlockPos()));
		}
	}

	/** The machine finished an operation: credit the owner when it is dark and a store is feeding it. */
	public void operationDone(Level level, MachineBlockEntity machine) {
		if (level instanceof ServerLevel server && server.isDarkOutside()) {
			ModCriteria.fireJournalMilestone(server, machine.getOwner(), JournalMilestone.NIGHT_SHIFT,
					() -> fedByStore(server, machine.getBlockPos()));
		}
	}

	private static boolean fedByCable(ServerLevel level, BlockPos pos) {
		for (Direction side : Direction.values()) {
			if (feedingNetwork(level, pos, side) != null) {
				return true;
			}
		}
		return false;
	}

	/** A store touching the machine pushes straight into it; one further away feeds the machine's line. */
	private static boolean fedByStore(ServerLevel level, BlockPos pos) {
		long since = level.getGameTime() - RECENT_TICKS;
		for (Direction side : Direction.values()) {
			if (level.getBlockEntity(pos.relative(side)) instanceof MachineBlockEntity store
					&& isChargedStore(store, side.getOpposite())) {
				return true;
			}
			EnergyNetwork network = feedingNetwork(level, pos, side);
			if (network != null && network.diagnostics().storeGave(since)) {
				return true;
			}
		}
		return false;
	}

	/** The network behind the cable on {@code side}, when it lately handed EU to the machine; otherwise nothing. */
	@Nullable
	private static EnergyNetwork feedingNetwork(ServerLevel level, BlockPos pos, Direction side) {
		BlockPos cable = pos.relative(side);
		EnergyNetwork network = NetworkManager.networkAt(level, cable);
		return network != null && network.diagnostics().gaveTo(cable, pos, level.getGameTime() - RECENT_TICKS)
				? network : null;
	}

	private static boolean isChargedStore(MachineBlockEntity block, Direction face) {
		return block.isEnergyStorageSink() && block.energyRoleForFace(face).canExtract()
				&& block.getEnergyStorage().getAmount() > 0;
	}
}
