package dev.alaindustrial.block.entity;

import dev.alaindustrial.Config;
import dev.alaindustrial.block.QuarryControllerBlock;
import dev.alaindustrial.block.QuarryFoundationBlock;
import dev.alaindustrial.block.entity.machine.SyncChannels;
import dev.alaindustrial.block.entity.quarry.QuarryCooling;
import dev.alaindustrial.block.entity.quarry.QuarryDigger;
import dev.alaindustrial.block.entity.quarry.QuarryDrillBodies;
import dev.alaindustrial.block.entity.quarry.QuarryDrillEffects;
import dev.alaindustrial.block.entity.quarry.QuarryExtras;
import dev.alaindustrial.block.entity.quarry.QuarryFrameLayout;
import dev.alaindustrial.block.entity.quarry.QuarryFrameShapes;
import dev.alaindustrial.block.entity.quarry.QuarryFrameWorld;
import dev.alaindustrial.block.entity.quarry.QuarryWorkStatus;
import dev.alaindustrial.core.energy.EnergyRole;
import dev.alaindustrial.core.energy.EnergyTier;
import dev.alaindustrial.core.fluid.FluidPort;
import dev.alaindustrial.core.fluid.FluidPortHost;
import dev.alaindustrial.core.quarry.QuarryProjection;
import dev.alaindustrial.core.structure.QuarryFrameScan.Status;
import dev.alaindustrial.core.structure.QuarryFrameScan;
import dev.alaindustrial.menu.QuarryControllerMenu;
import dev.alaindustrial.registry.ModContent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

// size-justified: the controller of a whole multiblock - the frame's scan, painting and port, the digger's host (bit
// slot, buffer, energy, owner), its water and redstone, and the screen's channels; the cycle, the cooling and the
// frame's world rules already live in their own classes in block/entity/quarry.
/**
 * The brain of a quarry (MOD-950, stage A of MOD-637): it reads the portal frame around it, lights up when the frame
 * stands, opens its tower's foundation as the power socket, and tells the player what is wrong when it does not.
 * Since stage B (MOD-951) it digs: a {@link QuarryDigger} works the pit into the {@value #BUFFER_SLOTS}-slot buffer,
 * wearing the drill bit in slot {@value #BIT_SLOT}; the buffer is output only, the bit slot input only, so automation
 * through the socket foundation can take the haul and bring a fresh bit.
 *
 * <p><b>Never asleep.</b> The periodic scan is the only thing that notices a frame taken apart out of neighbour range
 * — a beam broken at the far tower is nobody's neighbour here — so a sleeping controller would leave a broken frame
 * looking whole, the lesson of the crystal farm.
 *
 * <p><b>What the frame paints, and what it does not.</b> Only two blocks change: this head's {@code formed} panel and
 * the {@code port} of the socket foundation straight below it, in the bottom layer of the tower. Both sit at fixed
 * offsets from this block, so taking the frame apart needs no remembered box: the socket is closed by the next failed
 * scan, or at once when this block goes. The rest of the frame turns into the designer's model later (stages C/D).
 */
public class QuarryControllerBlockEntity extends MachineBlockEntity
		implements MenuProvider, Overclockable, FluidPortHost {

	/** The drill bit's slot. */
	public static final int BIT_SLOT = 0;
	/** The first slot of the buffer the haul goes into. */
	public static final int BUFFER_START = 1;
	/** Slots of the buffer. */
	public static final int BUFFER_SLOTS = 27;
	public static final int SLOT_COUNT = BUFFER_START + BUFFER_SLOTS;

	/** The screen's channels: the four of every machine, then the digger's and the frame's state. */
	public enum Channel {
		ENERGY, CAPACITY, PROGRESS, MAX_PROGRESS, STATUS, FRAME_STATUS, LAYER, LAYERS, LAYER_PERMILLE,
		/** MOD-952: the drill's heat and the water tank, per mille of their scale; the redstone mode. */
		HEAT_PERMILLE, WATER_PERMILLE, REDSTONE,
		/**
		 * Quarry 1.0: the water in mB, the frame's spans and tier, the layer's height, the minutes left at the
		 * present speed (an upper bound: air costs nothing) and the experience kept.
		 */
		WATER_MB, SPAN_X, SPAN_Z, TIER, LAYER_Y, MINUTES_LEFT, EXPERIENCE,
		/** Quarry 1.0: where the frame's first broken rule is, for the status row. */
		PROBLEM_X, PROBLEM_Y, PROBLEM_Z,
		/** Quarry 1.0: the frame ghost - shown or not, its spans and its turn. */
		PROJECTION_SHOWN, PROJECTION_ALONG, PROJECTION_ACROSS, PROJECTION_TURN
	}

	public static final int DATA_COUNT = Channel.values().length;

	private final QuarryDigger digger = new QuarryDigger();
	/** The module, the junk filter and the experience (Quarry 1.0). */
	public final QuarryExtras extras = new QuarryExtras(this::setChanged);
	/** The drill's solid bodies (MOD-952): a player bumps into the drill, which is otherwise only drawn. */
	private final QuarryDrillBodies bodies = new QuarryDrillBodies();

	/** The water tank and the drill's heat (MOD-952). */
	public final QuarryCooling cooling = new QuarryCooling(this::setChanged);
	/** How a redstone signal on the main tower is read (MOD-952), as the block breaker reads one. */
	private BlockBreakerBlockEntity.RedstoneMode redstoneMode = BlockBreakerBlockEntity.RedstoneMode.IGNORE;
	/** Whether a block of the main tower was powered at the last scan. */
	private boolean powered;

	private QuarryFrameScan.Result result = QuarryFrameScan.Result.unscanned();
	private int scanCooldown;
	/** Whether this loaded controller has swept its frame's shells once ({@link QuarryFrameWorld#sweepShells}). */
	private boolean swept;
	/** The frame this controller painted formed, or {@code null}: what to unpaint, and what the renderer draws. */
	private @Nullable QuarryFrameLayout layout;

	public QuarryControllerBlockEntity(BlockPos pos, BlockState state) {
		// HV in, nothing out: the quarry is a consumer, and the spec puts it on a 512 EU/t line.
		super(ModContent.QUARRY_CONTROLLER_BE.get(), pos, state, EnergyTier.HV, SLOT_COUNT,
				Math.max(0, Config.quarryBuffer), EnergyTier.HV.maxVoltage(), 0L);
	}

	/** Every face takes power: the head has no front (see {@link QuarryControllerBlock}). */
	@Override
	public EnergyRole energyRoleForFace(Direction worldFace) {
		return EnergyRole.IN;
	}

	/** Re-arms the scan for the next tick — called when a neighbour changes or the block is placed. */
	public void requestScan() {
		scanCooldown = 0;
		wake();
	}

	@Override
	protected int onServerTick(Level level, BlockPos pos, BlockState state) {
		if (scanCooldown > 0) {
			scanCooldown--;
		} else {
			scanCooldown = Math.max(1, Config.quarryScanIntervalTicks);
			rescan(level, pos, state);
		}
		if (level instanceof ServerLevel server && layout != null && result.formed()) {
			boolean steaming = cooling.tick(digger.inWater());
			if (!Config.quarryDiggingEnabled) {
				digger.switchedOff();
			} else if (!redstoneMode.allows(powered)) {
				digger.redstoneStopped();
			} else {
				digger.tick(server, pos, layout, result.tier(), host);
			}
			if (hasDrillBit()) {
				bodies.update(server, layout, digger);
				QuarryDrillEffects.tick(server, layout, digger, cooling.heatPermille(), cooling.overheated(), steaming);
			} else {
				bodies.clear();
			}
		} else {
			digger.notFormed();
			bodies.clear();
		}
		progress = digger.opElapsed();
		maxProgress = digger.opTicks();
		return 0;
	}

	/** The digger's view of this controller: the bit slot, the buffer, the energy and the owner. */
	private final QuarryDigger.Host host = new QuarryDigger.Host() {
		@Override
		public ItemStack bit() {
			return items.get(BIT_SLOT);
		}

		@Override
		public void setBit(ItemStack bit) {
			items.set(BIT_SLOT, bit);
			setChanged();
		}

		@Override
		public boolean fits(List<ItemStack> stacks) {
			List<ItemStack> buffer = new ArrayList<>(BUFFER_SLOTS);
			for (int i = BUFFER_START; i < SLOT_COUNT; i++) {
				buffer.add(items.get(i).copy());
			}
			for (ItemStack stack : stacks) {
				ItemStack rest = stack.copy();
				merge(buffer, rest);
				if (!rest.isEmpty()) {
					return false;
				}
			}
			return true;
		}

		@Override
		public void store(ItemStack stack) {
			List<ItemStack> buffer = items.subList(BUFFER_START, SLOT_COUNT);
			merge(buffer, stack);
			setChanged();
		}

		@Override
		public long energy() {
			return energy.getAmount();
		}

		@Override
		public void spend(long eu) {
			energy.drainInternal(eu);
		}

		@Override
		public @Nullable UUID owner() {
			return getOwner();
		}

		@Override
		public String ownerName() {
			String name = getOwnerName();
			return name == null || name.isBlank() ? "AlaQuarry" : name;
		}

		@Override
		public void changed() {
			setChanged();
		}

		@Override
		public void moved() {
			setChanged();
			syncBlockEntityToClient();
		}

		@Override
		public boolean overheated() {
			return cooling.overheated();
		}

		@Override
		public void drilled(boolean inWater) {
			cooling.drilled(inWater);
		}

		@Override
		public long capacity() {
			return energy.getCapacity();
		}

		@Override
		public void refund(long eu) {
			// Not a delivery: the quarry takes back its own payment, so no transfer hook fires (EnergyBuffer).
			energy.receiveInternal(eu);
		}

		@Override
		public ItemStack tool() {
			return QuarryExtras.tool(level == null ? null : level.registryAccess(), module());
		}

		@Override
		public long scaleEu(long eu) {
			return Math.round(eu * module().euFactor() * overclockEnergyRatio());
		}

		@Override
		public int scaleDrillTicks(int ticks) {
			float bit = items.get(BIT_SLOT).is(ModContent.DIAMOND_QUARRY_DRILL_BIT.get())
					? Config.quarryDiamondBitDrillFactor : 1.0F;
			return effectiveDuration(Math.max(1, Math.round(ticks * bit)));
		}

		@Override
		public int scaleMoveTicks(int ticks) {
			return ticks <= 0 ? 0 : effectiveDuration(ticks);
		}

		@Override
		public boolean junk(ItemStack stack) {
			return extras.junk(stack);
		}

		@Override
		public void experience(int points) {
			extras.addExperience(points);
		}
	};

	/** The module in the panel's bottom arm. */
	public QuarryExtras.Module module() {
		return QuarryExtras.Module.of(getUpgradeStack(BOTTOM_ARM));
	}

	/** The panel arm the quarry's module goes in. */
	public static final int BOTTOM_ARM = 3;

	/** A reference length the chips' energy trade is read at: an operation's EU is draw x duration. */
	private static final int RATIO_PROBE = 1000;

	/**
	 * How much more an operation costs with the chips in: their draw over their time, read through the base's helpers
	 * (the global speed multiplier cancels out, as it is energy-neutral).
	 */
	private double overclockEnergyRatio() {
		double ratio = (double) effectiveEuPerTick(RATIO_PROBE) * effectiveDuration(RATIO_PROBE)
				/ ((double) RATIO_PROBE * RATIO_PROBE);
		return Math.max(1.0D, ratio);
	}

	/** The per-tick draw of a block of stone, the base the overclocker cap is read against. */
	@Override
	public int baseEuPerTick() {
		return (int) stonePerTick();
	}

	/** The water tank on every face: the socket lends it ({@code FluidHostRedirect}); it takes water only. */
	@Override
	public FluidPort fluidPort(Direction side) {
		return cooling.waterTank;
	}

	public BlockBreakerBlockEntity.RedstoneMode redstoneMode() {
		return redstoneMode;
	}

	public void setRedstoneMode(BlockBreakerBlockEntity.RedstoneMode mode) {
		if (mode != redstoneMode) {
			redstoneMode = mode;
			setChanged();
		}
	}

	/** The drill's heat now, for gametests. */
	public int heat() {
		return cooling.heat();
	}

	/** Merges {@code stack} into {@code slots}: onto matching stacks first, then into empty slots. */
	private static void merge(List<ItemStack> slots, ItemStack stack) {
		for (int i = 0; i < slots.size() && !stack.isEmpty(); i++) {
			ItemStack slot = slots.get(i);
			if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, stack)) {
				int moved = Math.min(stack.getCount(), slot.getMaxStackSize() - slot.getCount());
				if (moved > 0) {
					slot.grow(moved);
					stack.shrink(moved);
				}
			}
		}
		for (int i = 0; i < slots.size() && !stack.isEmpty(); i++) {
			if (slots.get(i).isEmpty()) {
				slots.set(i, stack.split(Math.min(stack.getCount(), stack.getMaxStackSize())));
			}
		}
	}

	private void rescan(Level level, BlockPos pos, BlockState state) {
		result = QuarryFrameWorld.scan(level, pos);
		boolean formed = result.formed();
		boolean wasFormed = layout != null;
		QuarryFrameLayout before = layout;
		QuarryFrameLayout now = formed ? QuarryFrameLayout.of(result, pos.getY()) : null;
		if (layout != null && !layout.equals(now)) {
			QuarryFrameWorld.paint(level, layout, shapesOf(level, pos, layout), false, null);
			QuarryFrameShapes.unregister(level, pos);
		}
		if (now != null) {
			if (QuarryFrameShapes.registered(level, pos) == null || !now.equals(layout)) {
				QuarryFrameShapes.register(level, pos, now);
			}
			// Every scan, not only on the change: a cell broken and placed back while the frame stood comes in loose.
			QuarryFrameWorld.paint(level, now, shapesOf(level, pos, now), true, null);
			if (!swept || !now.equals(layout)) {
				QuarryFrameWorld.sweepShells(level, now, shapesOf(level, pos, now));
				swept = true;
			}
		}
		if (!Objects.equals(layout, now)) {
			layout = now;
			setChanged();
			syncBlockEntityToClient();
		}
		// The controller is a cell of its frame, so the paint sets its flag; this catches a flag no frame owns.
		BlockState current = level.getBlockState(pos);
		if (!formed && current.getValue(QuarryControllerBlock.FORMED)) {
			level.setBlock(pos, current.setValue(QuarryControllerBlock.FORMED, false), Block.UPDATE_ALL);
		}
		if (before != null && !Objects.equals(before, now)) {
			setPorts(level, pos, before, false); // the old frame's foot; the new one opens below
		}
		if (now != null) {
			setPorts(level, pos, now, true);
		} else {
			setPort(level, QuarryFoundationBlock.foundationBelow(pos), pos, false);
		}
		powered = formed && QuarryFrameWorld.mainTowerPowered(level, now, pos);
		if (level instanceof ServerLevel server) {
			if (formed && !wasFormed) {
				server.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.6f, 1.2f);
			} else if (!formed) {
				markProblem(server, wasFormed);
			}
		}
	}

	/** The shapes registered for this controller's frame, or the frame's own if none are registered yet. */
	private static Map<Long, VoxelShape> shapesOf(Level level, BlockPos pos, QuarryFrameLayout frame) {
		Map<Long, VoxelShape> registered = QuarryFrameShapes.registered(level, pos);
		return registered != null ? registered : QuarryFrameShapes.cells(frame);
	}

	/**
	 * Registers the remembered frame's shapes as soon as the block entity knows its level: on the server after a chunk
	 * load, on the client when the chunk arrives, so the frame is solid before the first scan.
	 */
	@Override
	public void setLevel(Level level) {
		super.setLevel(level);
		if (layout != null) {
			QuarryFrameShapes.register(level, getBlockPos(), layout);
		}
	}

	/** The frame as last painted, for the renderer; {@code null} while the frame is not formed. */
	public @Nullable QuarryFrameLayout layout() {
		return layout;
	}

	/**
	 * Opens or closes the foundation's port. Written with neighbour updates, so the cable next to it re-draws its arm
	 * and the energy network re-reads the endpoint on the same tick.
	 */
	private static void setPort(Level level, BlockPos foundation, BlockPos controller, boolean open) {
		if (!level.isLoaded(foundation)) {
			return;
		}
		BlockState state = level.getBlockState(foundation);
		if (!(state.getBlock() instanceof QuarryFoundationBlock)) {
			return;
		}
		int to = QuarryFoundationBlock.toController(controller.getX() - foundation.getX(),
				controller.getZ() - foundation.getZ());
		BlockState wanted = open ? state.setValue(QuarryFoundationBlock.PORT, true)
				.setValue(QuarryFoundationBlock.TO_CONTROLLER, to) : state.setValue(QuarryFoundationBlock.PORT, false);
		if (!wanted.equals(state)) {
			level.setBlock(foundation, wanted, Block.UPDATE_ALL);
		}
	}

	/**
	 * Opens or closes the ports of the main tower's foot - the tower the controller stands on (Quarry 1.0 round 2): a
	 * cable, a pipe or a water line takes its four corner foundations from any open side, and the foundation straight
	 * under the controller, the socket a world saved before keeps its cable on. Only the corners: the model's corner
	 * posts are whole blocks flush with the cell, while the middle of each side is set back two pixels, and a pipe
	 * there hung in the air (owner, 2026-12-01). Closing reaches all nine, whatever an earlier build opened.
	 */
	private static void setPorts(Level level, BlockPos controller, QuarryFrameLayout frame, boolean open) {
		for (int[] tower : frame.towers()) {
			if (controller.getX() < tower[0] || controller.getX() >= tower[0] + QuarryFrameScan.TOWER
					|| controller.getZ() < tower[1] || controller.getZ() >= tower[1] + QuarryFrameScan.TOWER) {
				continue;
			}
			for (int dx = 0; dx < QuarryFrameScan.TOWER; dx++) {
				for (int dz = 0; dz < QuarryFrameScan.TOWER; dz++) {
					BlockPos foundation = new BlockPos(tower[0] + dx, frame.baseY(), tower[1] + dz);
					boolean corner = dx != QuarryFrameScan.TOWER / 2 && dz != QuarryFrameScan.TOWER / 2;
					boolean socket = foundation.getX() == controller.getX() && foundation.getZ() == controller.getZ();
					setPort(level, foundation, controller, open && (corner || socket));
				}
			}
		}
	}

	/**
	 * Smoke where the player has to look, every scan while the frame is not whole; one note when it has just come
	 * apart, because the player is usually looking elsewhere when a creeper takes a tower out.
	 */
	private void markProblem(ServerLevel level, boolean justBroke) {
		BlockPos where = new BlockPos(result.x(), result.y(), result.z());
		level.sendParticles(ParticleTypes.SMOKE, where.getX() + 0.5, where.getY() + 0.5, where.getZ() + 0.5,
				12, 0.3, 0.3, 0.3, 0.01);
		if (justBroke) {
			level.playSound(null, getBlockPos(), SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.5f, 1.4f);
		}
	}

	/**
	 * The frame cannot outlive its brain: the port of the foundation below closes the moment this block goes, or a
	 * cable would stay joined to a socket that leads nowhere.
	 */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		bodies.clear();
		if (level != null) {
			setPort(level, QuarryFoundationBlock.foundationBelow(pos), pos, false);
			if (layout != null) {
				setPorts(level, pos, layout, false);
				// The rest of the frame comes back as blocks; this cell is on its way out and is not touched.
				QuarryFrameWorld.paint(level, layout, shapesOf(level, pos, layout), false, pos);
				QuarryFrameShapes.unregister(level, pos);
			}
		}
		super.preRemoveSideEffects(pos, state);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (layout != null) {
			output.putIntArray("Frame", layout.toArray());
		}
		digger.save(output);
		extras.save(output);
		output.putBoolean("ProjectionShown", projectionShown);
		output.putIntArray("Projection", new int[] {projectionAlong, projectionAcross, projectionTurn});
		cooling.save(output);
		output.putInt("RedstoneMode", redstoneMode.ordinal());
	}

	@Override
	protected void loadMachineData(ValueInput input) {
		super.loadMachineData(input);
		digger.load(input);
		extras.load(input);
		projectionShown = input.getBooleanOr("ProjectionShown", false);
		int[] projection = input.getIntArray("Projection").orElse(null);
		if (projection != null && projection.length == 3) {
			projectionAlong = projection[0];
			projectionAcross = projection[1];
			projectionTurn = projection[2];
		}
		cooling.load(input);
		redstoneMode = BlockBreakerBlockEntity.RedstoneMode.byOrdinal(input.getIntOr("RedstoneMode", 0));
		layout = QuarryFrameLayout.fromArray(input.getIntArray("Frame").orElse(null));
		// On the client this is the update tag: the frame's shapes follow it, formed or not.
		if (level != null) {
			if (layout != null) {
				QuarryFrameShapes.register(level, getBlockPos(), layout);
			} else {
				QuarryFrameShapes.unregister(level, getBlockPos());
			}
		}
	}

	/** The status of the last scan, for gametests. */
	public Status status() {
		return result.status();
	}

	/** Whether a drill bit is in its slot; the renderer hangs the drill on the cart only then. */
	public boolean hasDrillBit() {
		return !items.get(BIT_SLOT).isEmpty();
	}

	/**
	 * A change to the bit slot reaches the client at once, whoever made it — a hand, a pipe, the drill wearing out —
	 * so the drill on the cart appears and goes with the bit.
	 */
	@Override
	public void setChanged() {
		super.setChanged();
		boolean bit = hasDrillBit();
		if (level != null && !level.isClientSide() && bit != syncedBit) {
			syncedBit = bit;
			syncBlockEntityToClient();
		}
	}

	/** Whether the client was last told a bit is in the slot. */
	private boolean syncedBit;

	/** What the digger is doing, or why it stands. */
	public QuarryWorkStatus workStatus() {
		return digger.status();
	}

	/** The work cycle itself, for gametests that read its step. */
	public QuarryDigger digger() {
		return digger;
	}

	// --- slots, screen and network need ---

	/** Only a drill bit goes in, into an empty bit slot; the buffer takes nothing from outside. */
	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return slot == BIT_SLOT && items.get(BIT_SLOT).isEmpty() && isDrillBit(stack);
	}

	/** Whether {@code stack} is a drill bit the quarry takes: the plain one or the diamond one (Quarry 1.0). */
	public static boolean isDrillBit(ItemStack stack) {
		return stack.is(ModContent.QUARRY_DRILL_BIT.get()) || stack.is(ModContent.DIAMOND_QUARRY_DRILL_BIT.get());
	}

	/** Automation takes the haul from the buffer, never the bit. */
	@Override
	protected boolean isOutputSlot(int slot) {
		return slot >= BUFFER_START && slot < SLOT_COUNT;
	}

	@Override
	protected SyncChannels createChannels() {
		return channels(Channel.class)
				.read(Channel.STATUS, () -> digger.status().ordinal())
				.read(Channel.FRAME_STATUS, () -> result.status().ordinal())
				.read(Channel.LAYER, digger::layerShown)
				.read(Channel.LAYERS, digger::layers)
				.read(Channel.LAYER_PERMILLE, digger::layerPermille)
				.read(Channel.HEAT_PERMILLE, cooling::heatPermille)
				.read(Channel.WATER_PERMILLE,
						() -> SyncChannels.permille(cooling.waterTank.amount, cooling.waterTank.capacity))
				.read(Channel.REDSTONE, () -> redstoneMode.ordinal())
				.read(Channel.WATER_MB, () -> short16(cooling.waterTank.amount))
				.read(Channel.SPAN_X, () -> layout == null ? 0 : result.spanX())
				.read(Channel.SPAN_Z, () -> layout == null ? 0 : result.spanZ())
				.read(Channel.TIER, () -> layout == null ? 0 : result.tier())
				.read(Channel.LAYER_Y, () -> layout == null ? 0 : layout.baseY() - Math.max(0, digger.layerShown() - 1))
				.read(Channel.MINUTES_LEFT, this::minutesLeft)
				.read(Channel.EXPERIENCE, () -> short16(extras.experience()))
				.read(Channel.PROBLEM_X, () -> short16(result.x()))
				.read(Channel.PROBLEM_Y, () -> short16(result.y()))
				.read(Channel.PROBLEM_Z, () -> short16(result.z()))
				.read(Channel.PROJECTION_SHOWN, () -> projectionShown ? 1 : 0)
				.read(Channel.PROJECTION_ALONG, () -> projectionAlong)
				.read(Channel.PROJECTION_ACROSS, () -> projectionAcross)
				.read(Channel.PROJECTION_TURN, () -> projectionTurn)
				.build();
	}

	@Override
	public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
		claimIfOwnerless(player);
		ContainerLevelAccess access = ContainerLevelAccess.create(getLevel(), getBlockPos());
		return new QuarryControllerMenu(syncId, inventory, this, access);
	}

	/**
	 * Its per-tick need for the network (ADR-049): a stone block's operation spread over its ticks. The buffer fills
	 * from what the line has left over, the way every big-buffer machine's does.
	 */
	@Override
	public long perTickDemand() {
		return Math.max(1L, Math.round(effectiveEuPerTick(baseEuPerTick()) * module().euFactor()));
	}

	/** A block of stone's drilling energy spread over its ticks, before any chip: the overclocker's base. */
	private static long stonePerTick() {
		int ticks = Math.max(1, Config.quarryStoneDrillTicks);
		long stone = Math.max(Config.quarryDrillMinEu, Math.round(Config.quarryDrillEuPerHardness * 1.5D));
		return Math.max(1L, stone / ticks);
	}

	/**
	 * Minutes the rest of the pit takes at the present speed, every cell counted as stone - an upper bound, since air
	 * and skipped cells cost nothing; 0 when there is no pit or it is done.
	 */
	private int minutesLeft() {
		if (layout == null || digger.layers() <= 0 || digger.status() == QuarryWorkStatus.DONE) {
			return 0;
		}
		long area = (long) result.spanX() * result.spanZ();
		double layersLeft = digger.layers() - digger.layerShown() + (1000 - digger.layerPermille()) / 1000.0D;
		long cells = Math.max(0L, Math.round(area * layersLeft));
		// Four cells a tile: the tile's travel and rope are shared by them.
		double perCell = host.scaleDrillTicks(Math.max(1, Config.quarryStoneDrillTicks))
				+ host.scaleMoveTicks(Math.max(1, 20 / Math.max(1, Config.quarryTravelBlocksPerSecond))) / 4.0D;
		return short16(Math.round(cells * perCell / 1200.0D));
	}

	// --- the frame ghost (Quarry 1.0) ---

	/** Whether this loose controller shows the ghost of a frame; the spans and the turn of that frame. */
	private boolean projectionShown;
	private int projectionAlong = 9;
	private int projectionAcross = 9;
	private int projectionTurn;

	/** What the screen's ghost buttons ask for. */
	public enum ProjectionChange {
		TOGGLE, ALONG_LESS, ALONG_MORE, ACROSS_LESS, ACROSS_MORE, TURN
	}

	/**
	 * Changes the ghost as the screen asks: the spans stay within the smallest span and the largest any tier allows;
	 * the client is told, because its renderer draws the ghost.
	 */
	public void changeProjection(ProjectionChange change) {
		int least = Math.max(1, Config.quarryMinSpan);
		int most = Math.max(least, Config.quarryMaxSpanTier3);
		switch (change) {
			case TOGGLE -> projectionShown = !projectionShown;
			case ALONG_LESS -> projectionAlong = Math.max(least, projectionAlong - 1);
			case ALONG_MORE -> projectionAlong = Math.min(most, projectionAlong + 1);
			case ACROSS_LESS -> projectionAcross = Math.max(least, projectionAcross - 1);
			case ACROSS_MORE -> projectionAcross = Math.min(most, projectionAcross + 1);
			case TURN -> projectionTurn = (projectionTurn + 1) % QuarryProjection.TURNS;
		}
		setChanged();
		syncBlockEntityToClient();
	}

	public boolean projectionShown() {
		return projectionShown;
	}

	public int projectionAlong() {
		return projectionAlong;
	}

	public int projectionAcross() {
		return projectionAcross;
	}

	public int projectionTurn() {
		return projectionTurn;
	}

	/** {@code value} clamped into the signed 16 bits a menu channel carries (SyncChannels). */
	private static int short16(long value) {
		return (int) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, value));
	}

	/** The drilling ticks of {@code ticks} after the bit and the chips in now: for gametests. */
	public int drillTicks(int ticks) {
		return host.scaleDrillTicks(ticks);
	}

	/** Gives the experience kept to {@code player}, from the screen's button. */
	public boolean giveExperience(Player player) {
		return extras.giveExperience(player);
	}

	/**
	 * A controller with no owner (set by a machine, not a player) is claimed by the first player who opens it: the
	 * quarry breaks as its owner, and without one it would stand for good (Quarry 1.0, audit defect 6).
	 */
	public void claimIfOwnerless(Player player) {
		if (getOwner() == null && !player.level().isClientSide()) {
			setOwner(player.getUUID(), player.getName().getString());
			setChanged();
		}
	}

	/**
	 * What the head says when clicked: the frame's size and tier, or the first broken rule and where. Green means the
	 * frame stands, red that it does not; the numbers are lifted out in white, because they are what the player goes
	 * looking for (the crystal farm's convention, MOD-522).
	 */
	public Component describeStatus() {
		String key = "message.alaindustrial.quarry." + statusKey(result.status());
		Component line = switch (result.status()) {
			case FORMED -> Component.translatable(key, value(result.spanX()), value(result.spanZ()),
					value(result.tier()), value(result.limit()));
			case TOO_SMALL -> Component.translatable(key, value(result.spanX()), value(result.spanZ()),
					value(Math.max(1, Config.quarryMinSpan)));
			case TOO_LARGE -> Component.translatable(key, value(result.spanX()), value(result.spanZ()),
					value(result.tier()), value(result.limit()));
			case NO_BRIDGE, CONTROLLER_NOT_ON_EDGE -> Component.translatable(key);
			case UNSCANNED -> Component.translatable(key);
			case TOWERS_NOT_FOUND -> result.x() == getBlockPos().getX() && result.z() == getBlockPos().getZ()
					? Component.translatable(key + ".vague")
					: at(key);
			default -> at(key);
		};
		return line.copy().withStyle(result.formed() ? ChatFormatting.GREEN : ChatFormatting.RED);
	}

	private Component at(String key) {
		return Component.translatable(key, value(result.x()), value(result.y()), value(result.z()));
	}

	private static Component value(int number) {
		return Component.literal(String.valueOf(number)).withStyle(ChatFormatting.WHITE);
	}

	private static String statusKey(Status status) {
		return switch (status) {
			case UNSCANNED -> "unscanned";
			case FORMED -> "formed";
			case CONTROLLER_NOT_ON_TOWER -> "not_on_tower";
			case CONTROLLER_NOT_ON_EDGE -> "not_on_edge";
			case TOWERS_NOT_FOUND -> "towers_not_found";
			case TOWER_INCOMPLETE -> "tower_incomplete";
			case TOO_SMALL -> "too_small";
			case TOO_LARGE -> "too_large";
			case PATH_BROKEN -> "path_broken";
			case NO_BRIDGE -> "no_bridge";
			case BRIDGE_BROKEN -> "bridge_broken";
			case SECOND_BRIDGE -> "second_bridge";
			case NO_CART -> "no_cart";
			case SECOND_CART -> "second_cart";
			case SECOND_CONTROLLER -> "second_controller";
		};
	}
}
