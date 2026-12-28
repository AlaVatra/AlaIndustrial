package dev.alaindustrial.block.entity;

import dev.alaindustrial.block.entity.machine.SyncChannels;
import dev.alaindustrial.core.energy.EnergyPort;
import dev.alaindustrial.core.energy.EnergyRole;
import dev.alaindustrial.core.energy.EnergyTier;
import dev.alaindustrial.core.energy.FaceEnergyPort;
import dev.alaindustrial.core.energy.IntakeMeter;
import dev.alaindustrial.menu.CreativeEnergySinkMenu;
import dev.alaindustrial.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The Creative Energy Sink (MOD-1016): a consumer that never fills, the pair of the creative source (MOD-479). It
 * loads generators, cables and stores on a test stand. No recipe, no drop.
 *
 * <h2>One limit for the whole block and the whole tick</h2>
 *
 * <p>The buffer holds only what came in during the current <b>game tick</b>; the first touch in a new tick moves it
 * to the {@link IntakeMeter} and starts the next one. The room every face offers is the limit minus that amount, so
 * six cables, a neighbour's push and another mod's pipe share one budget. The window follows the level's clock and
 * not this block's own tick: with the block's tick, whatever arrived before it and after it in one game tick would
 * be two budgets.
 *
 * <h2>"No limit" is still a number</h2>
 *
 * <p>The network adds up what its consumers would take ({@code LineEndpoints}), so a port that answered
 * {@code Long.MAX_VALUE} would overflow that sum next to any other machine. {@link #NO_LIMIT} is finite, far above
 * anything a line can deliver, and leaves room for millions of sinks.
 *
 * <h2>To the grid it is a machine</h2>
 *
 * <p>It tells its need per tick ({@link #perTickDemand}) and is no storage sink, so the line serves it in the
 * machines' turn (ADR-049) and battery boxes discharge into it.
 */
public class CreativeEnergySinkBlockEntity extends MachineBlockEntity implements MenuProvider, NoUpgradePanel {

	/** No slots: there is nothing to put into it. */
	public static final int MACHINE_SLOTS = 0;

	/** Top of the limit's scale, in EU/tick — the same scale as the creative source's output. */
	public static final int MAX_LIMIT = CreativeEnergySourceBlockEntity.MAX_OUTPUT;

	/** The limit a placed block starts with: the HV preset, like the creative source. */
	public static final int DEFAULT_LIMIT = CreativeEnergySourceBlockEntity.DEFAULT_OUTPUT;

	/** What a sink without a limit takes in one tick: finite on purpose, see the class doc. */
	public static final long NO_LIMIT = 1_000_000_000_000L;

	private boolean limited = true;
	private int limit = DEFAULT_LIMIT;
	private final IntakeMeter meter = new IntakeMeter();
	/** The game tick the buffer's content belongs to; meaningful once {@link #windowOpen}. */
	private long windowTick;
	private boolean windowOpen;
	private final EnergyPort intake = new FaceEnergyPort(new IntakePort(), EnergyRole.IN);

	/**
	 * GUI sync channels (MOD-712, BE-7). A channel is a whole {@code int}, and the three readouts are {@code long}s,
	 * so each takes a pair: its low 32 bits, then its high ones. The rates need the pair as much as the total does:
	 * with the limit off one tick may bring up to {@link #NO_LIMIT}, say from another mod's creative source, and a
	 * rate clamped to an {@code int} would disagree with the total beside it. The base four carry nothing here: the
	 * window has no energy bar.
	 */
	public enum Channel {
		ENERGY, CAPACITY, PROGRESS, MAX_PROGRESS, LIMITED, LIMIT,
		CURRENT_LOW, CURRENT_HIGH, AVERAGE_LOW, AVERAGE_HIGH, TOTAL_LOW, TOTAL_HIGH
	}

	/** Width of {@link #getDataAccess()}, which the menu's client stub sizes itself from (MOD-235). */
	public static final int DATA_COUNT = Channel.values().length;

	public CreativeEnergySinkBlockEntity(BlockPos pos, BlockState state) {
		super(ModContent.CREATIVE_ENERGY_SINK_BE.get(), pos, state, EnergyTier.HV, MACHINE_SLOTS,
				NO_LIMIT, NO_LIMIT, 0L);
	}

	@Override
	protected SyncChannels createChannels() {
		return channels(Channel.class)
				.override(Channel.ENERGY, () -> 0)
				.override(Channel.CAPACITY, () -> 0)
				.readWrite(Channel.LIMITED, () -> limited ? 1 : 0, value -> limited = value != 0)
				.readWrite(Channel.LIMIT, () -> limit, value -> limit = clampLimit(value))
				.read(Channel.CURRENT_LOW, () -> (int) meter.lastTick())
				.read(Channel.CURRENT_HIGH, () -> (int) (meter.lastTick() >> Integer.SIZE))
				.read(Channel.AVERAGE_LOW, () -> (int) meter.average())
				.read(Channel.AVERAGE_HIGH, () -> (int) (meter.average() >> Integer.SIZE))
				.read(Channel.TOTAL_LOW, () -> (int) meter.total())
				.read(Channel.TOTAL_HIGH, () -> (int) (meter.total() >> Integer.SIZE))
				.build();
	}

	// --- settings ------------------------------------------------------------------------------

	/** Whether the limit is on; off, the block takes whatever is offered. */
	public boolean isLimited() {
		return limited;
	}

	/** The limit the window holds, in EU/tick — kept while the limit is off. */
	public int getLimit() {
		return limit;
	}

	/** Clamp, don't reject: the end of the scale is what a value past it means. */
	public static int clampLimit(int requested) {
		return Math.max(0, Math.min(MAX_LIMIT, requested));
	}

	public void setLimited(boolean value) {
		if (limited != value) {
			limited = value;
			onSettingChanged();
		}
	}

	/** Set the limit and switch it on: choosing a number means wanting it applied. */
	public void setLimit(int requested) {
		int clamped = clampLimit(requested);
		if (limit != clamped || !limited) {
			limit = clamped;
			limited = true;
			onSettingChanged();
		}
	}

	private void onSettingChanged() {
		setChanged();
		wake();
	}

	/** Start the total from zero. The rates keep measuring: they describe the line, not the count. */
	public void resetTotal() {
		meter.resetTotal();
		setChanged();
	}

	/** EU per tick this block takes at most, all faces together. */
	public long effectiveLimit() {
		return limited ? limit : NO_LIMIT;
	}

	/** EU taken in during the last finished tick. */
	public long getCurrentIntake() {
		return meter.lastTick();
	}

	/** Average intake over the last {@link IntakeMeter#WINDOW_TICKS}, in EU/tick. */
	public long getAverageIntake() {
		return meter.average();
	}

	/** EU taken in since the last reset, finished ticks only. */
	public long getTotalIntake() {
		return meter.total();
	}

	// --- energy --------------------------------------------------------------------------------

	/** Every face takes energy; this block has no front. */
	@Override
	public EnergyRole energyRoleForFace(Direction worldFace) {
		return EnergyRole.IN;
	}

	/** One port for all six faces: the limit belongs to the block, not to a face. */
	@Override
	public EnergyPort energyPort(Direction worldFace) {
		return intake;
	}

	/** The limit itself: with energy at hand this block takes exactly that much every tick. */
	@Override
	public long perTickDemand() {
		return effectiveLimit();
	}

	/** The buffer seen through this tick's budget. */
	private final class IntakePort implements EnergyPort {
		@Override
		public long insert(long maxAmount, Txn txn) {
			// Before the buffer joins the transaction, so a rollback returns to the new tick's start.
			openWindow();
			long room = effectiveLimit() - energy.getAmount();
			return room > 0 ? energy.insert(Math.min(maxAmount, room), txn) : 0L;
		}

		@Override
		public long extract(long maxAmount, Txn txn) {
			return 0L;
		}

		@Override
		public long getAmount() {
			openWindow();
			return energy.getAmount();
		}

		@Override
		public long getCapacity() {
			return effectiveLimit();
		}

		@Override
		public boolean supportsInsertion() {
			return true;
		}

		@Override
		public boolean supportsExtraction() {
			return false;
		}
	}

	/**
	 * In a new game tick, book what the last one brought and empty the buffer; within a tick, nothing. What a load
	 * left in the buffer goes to the total alone: the tick it came in was never measured.
	 */
	private void openWindow() {
		if (level == null || level.isClientSide()) {
			return;
		}
		long now = level.getGameTime();
		if (windowOpen && now == windowTick) {
			return;
		}
		if (windowOpen) {
			meter.close(energy.drainInternal(energy.getAmount()), now - windowTick);
		} else {
			meter.addToTotal(energy.drainInternal(energy.getAmount()));
		}
		windowTick = now;
		windowOpen = true;
	}

	// --- tick ----------------------------------------------------------------------------------

	@Override
	protected int onServerTick(Level level, BlockPos pos, BlockState state) {
		openWindow();
		// What has arrived this tick already counts, or the block would fall asleep over its first packet.
		boolean working = meter.isActive() || energy.getAmount() > 0;
		updateLit(working);
		return working ? 0 : IDLE_SLEEP_TICKS;
	}

	// --- inventory -----------------------------------------------------------------------------

	/** A creative instrument earns nobody statistics, like the creative source. */
	@Override
	public boolean tracksOwner() {
		return false;
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return false;
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		return new int[0];
	}

	// --- persistence ---------------------------------------------------------------------------

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putBoolean("Limited", limited);
		output.putInt("Limit", limit);
		output.putLong("Total", meter.total());
	}

	@Override
	protected void loadMachineData(ValueInput input) {
		super.loadMachineData(input);
		limited = input.getBooleanOr("Limited", true);
		limit = clampLimit(input.getIntOr("Limit", DEFAULT_LIMIT));
		meter.restore(input.getLongOr("Total", 0L));
		// The saved buffer is the last tick before the save; the first window after the load books it.
		windowOpen = false;
	}

	// --- menu ----------------------------------------------------------------------------------

	@Override
	public AbstractContainerMenu createMenu(int syncId, Inventory playerInventory, Player player) {
		return new CreativeEnergySinkMenu(syncId, playerInventory, this,
				ContainerLevelAccess.create(level, getBlockPos()));
	}
}
