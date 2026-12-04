package dev.alaindustrial.block.entity;

import dev.alaindustrial.Config;
import dev.alaindustrial.block.entity.machine.FireHeat;
import dev.alaindustrial.block.entity.machine.SyncChannels;
import dev.alaindustrial.block.entity.machine.UpgradePanel;
import dev.alaindustrial.core.energy.EnergyPort;
import dev.alaindustrial.core.energy.EnergyTier;
import dev.alaindustrial.core.environment.DrawMeter;
import dev.alaindustrial.core.environment.FuelRuntime;
import dev.alaindustrial.core.environment.GeneratorConfig;
import dev.alaindustrial.core.environment.LavaBurnTally;
import dev.alaindustrial.core.environment.LiquidFuel;
import dev.alaindustrial.core.fluid.FluidAmounts;
import dev.alaindustrial.core.fluid.FluidHolder;
import dev.alaindustrial.core.fluid.FluidPort;
import dev.alaindustrial.core.fluid.FluidPortHost;
import dev.alaindustrial.core.fluid.FluidTank;
import dev.alaindustrial.core.heat.HeatSource;
import dev.alaindustrial.item.fluid.BucketFluids;
import dev.alaindustrial.item.fluid.FluidTankContents;
import dev.alaindustrial.item.fluid.ItemFluid;
import dev.alaindustrial.menu.DieselGeneratorMenu;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.registry.ModDataComponents;
import dev.alaindustrial.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * LV diesel generator (MOD-261): burns diesel, fuel oil or biofuel from its tank into EU. One tank of one fuel at a
 * time, burnt straight out of the tank at {@link LiquidFuel#payTick} (1 mB a tick by default), so the tank the HUD
 * mods read is the fuel the generator really has; the output follows the fuel in it ({@link LiquidFuel#euPerTick}).
 *
 * <p>The pieces of the geothermal generator it shares are held, not copied: the heat for the machine on top
 * ({@link FireHeat}, level 1), the runtime readout ({@link FuelRuntime}), the burnt-fuel tally
 * ({@link LavaBurnTally}, counted in mB of whatever burnt) and the cistern chip's doubled tank. Lava and every other
 * fluid stay out: the tank takes only the three conventional fuel tags.
 */
public class DieselGeneratorBlockEntity extends AbstractGeneratorBlockEntity
		implements MenuProvider, FluidPortHost, FireHeat.Host, FuelRuntime.Source, LavaBurnTally.Source {
	/** A fuel bucket or a fuel capsule, emptied into the tank. */
	public static final int INPUT_SLOT = 0;
	/** The emptied bucket or capsule. */
	public static final int OUTPUT_SLOT = 1;
	/** The soot the burnt fuel leaves: an output slot, never filled from outside. */
	public static final int SOOT_SLOT = 2;
	/** Machine-slot count (indices before the upgrade block): the client menu stub sizes its container from this. */
	public static final int SLOT_COUNT = 3;

	/** Fuel tank capacity without a cistern chip: 10 buckets, in mB. */
	public static final long TANK_CAPACITY = FluidAmounts.BUCKET * 10;
	/** The cistern chip doubles the tank, as it does the geothermal generator's. */
	public static final int CISTERN_FACTOR = 2;
	/** Fuel tank capacity with a cistern chip: 20 buckets, in mB. The most this generator ever holds. */
	public static final long CISTERN_TANK_CAPACITY = TANK_CAPACITY * CISTERN_FACTOR;

	private static final String KEY_TANK = "FluidTank";
	/** Save key of the burn debt below one mB; written only while it is not zero. */
	private static final String KEY_BURN_DEBT = "BurnDebt";
	/** Save key of the fuel burnt towards the next soot, in mB; written only while it is not zero. */
	private static final String KEY_SOOT_MB = "SootMb";
	/** Save keys of the burnt-fuel tally: written only once something was counted. */
	private static final String KEY_FUEL_BURNT_MB = "StatsFuelBurntMb";
	private static final String KEY_FUEL_EU = "StatsFuelEu";

	/** What the burn ticks so far still owe the tank, in {@code 1 / burnTicksPerBucket} mB ({@link LiquidFuel}). */
	private long burnDebt;
	/** Fuel burnt since the last soot, in mB; kept in the save so a soot is never lost to a reload. */
	private long sootMb;

	/** The heat the machine standing on the generator gets while fuel really burns: level 1. */
	private final FireHeat fireHeat = new FireHeat(HeatSource.DIESEL_GENERATOR);
	/** What the line draws from this generator; runs only while the statistics chip measures. */
	private final DrawMeter drawMeter = new DrawMeter();
	/** Fuel burnt and the EU it gave, counted only while the statistics chip measures. */
	private final LavaBurnTally fuelBurnt = new LavaBurnTally();

	/**
	 * Fuel-only tank, insertable from any side, never extractable (the generator burns its own fuel). Sized for the
	 * cistern; what it accepts follows the chip. A tank over its current capacity (fuel kept from a broken generator
	 * that had a cistern) takes nothing until it burns down below it.
	 */
	public final FluidTank fluidTank = new FluidTank(CISTERN_TANK_CAPACITY,
			fluid -> fuelOf(fluid) != null,
			fluid -> false,
			this::setChanged) {
		@Override
		public long insert(FluidHolder fluid, long maxAmount, EnergyPort.Txn txn) {
			long room = tankCapacityMb() - amount;
			return room <= 0 ? 0 : super.insert(fluid, Math.min(maxAmount, room), txn);
		}

		@Override
		public long getCapacity() {
			return tankCapacityMb();
		}
	};

	public DieselGeneratorBlockEntity(BlockPos pos, BlockState state) {
		super(ModContent.DIESEL_GENERATOR_BE.get(), pos, state, EnergyTier.LV, SLOT_COUNT,
				GeneratorConfig.dieselGeneratorBuffer,
				EnergyTier.LV.maxVoltage());
		this.maxProgress = (int) TANK_CAPACITY;
	}

	/**
	 * The fuel {@code fluid} is by its conventional tag, or {@code null} for anything this generator does not burn
	 * (lava, water, oil, an empty holder).
	 */
	public static @Nullable LiquidFuel fuelOf(FluidHolder fluid) {
		return fluid.isEmpty() ? null : fuelOf(fluid.fluid());
	}

	/** {@link #fuelOf(FluidHolder)} for a bare fluid. */
	public static @Nullable LiquidFuel fuelOf(Fluid fluid) {
		if (fluid == Fluids.EMPTY) {
			return null;
		}
		FluidState state = fluid.defaultFluidState();
		if (state.is(ModTags.Fluids.C_DIESEL)) {
			return LiquidFuel.DIESEL;
		}
		if (state.is(ModTags.Fluids.C_FUEL_OIL)) {
			return LiquidFuel.FUEL_OIL;
		}
		if (state.is(ModTags.Fluids.C_BIOFUEL)) {
			return LiquidFuel.BIOFUEL;
		}
		return null;
	}

	/** The tank's current capacity in mB: 10 buckets, 20 with a cistern. */
	private long tankCapacityMb() {
		return hasCistern() ? CISTERN_TANK_CAPACITY : TANK_CAPACITY;
	}

	/** Whether a cistern chip sits in the upgrade panel. */
	public boolean hasCistern() {
		for (int i = 0; i < UpgradePanel.SLOT_COUNT; i++) {
			if (getUpgradeStack(i).is(ModContent.CISTERN_CHIP.get())) {
				return true;
			}
		}
		return false;
	}

	/** The cistern stays in while the tank holds more than fits without it, as on the geothermal generator. */
	@Override
	public boolean mayRemoveUpgrade(ItemStack chip) {
		return !chip.is(ModContent.CISTERN_CHIP.get()) || fluidTank.amount <= TANK_CAPACITY;
	}

	/** Every face exposes the real tank: what a pipe fills is what the GUI and the HUD mods show. */
	@Override
	public FluidPort fluidPort(Direction side) {
		return fluidTank;
	}

	/** The fuel in the tank, or {@code null} when it is empty. */
	public @Nullable LiquidFuel currentFuel() {
		return fuelOf(fluidTank.fluid);
	}

	/** The mechanical EU/t the fuel in the tank makes, before the global multiplier; 0 with an empty tank. */
	public int euPerBurnTick() {
		LiquidFuel fuel = currentFuel();
		return fuel == null || fluidTank.amount <= 0 ? 0 : fuel.euPerTick();
	}

	/** What one burn tick puts in the buffer: {@link #euPerBurnTick()} after the base tick's global multiplier. */
	public int effectiveEuPerTick() {
		int mechanical = euPerBurnTick();
		return mechanical <= 0 ? 0 : Math.max(1, Math.round(mechanical * Config.globalEuRateMultiplier));
	}

	@Override
	protected int produce(Level level, BlockPos pos, BlockState state) {
		measureDraw();
		loadFiller();
		int made = burn(level, pos);
		this.progress = (int) Math.min(Integer.MAX_VALUE, fluidTank.amount);
		this.maxProgress = (int) tankCapacityMb();
		fireHeat.update(level, pos, made > 0);
		return made;
	}

	/**
	 * Empty one fuel bucket or capsule from the input slot into the tank when it takes the whole bucket, and put the
	 * empty container in the output slot. All or nothing, like the geothermal generator's filler.
	 */
	private void loadFiller() {
		ItemStack input = items.get(INPUT_SLOT);
		Fluid fluid = fillerFluid(input);
		if (fluid == Fluids.EMPTY) {
			return;
		}
		ItemStack container = emptyContainer(input);
		FluidHolder holder = FluidHolder.of(fluid);
		boolean sameFuel = fluidTank.fluid.isEmpty() || fluidTank.fluid.equals(holder);
		if (!sameFuel || tankCapacityMb() - fluidTank.amount < FluidAmounts.BUCKET || !canReturn(container)) {
			return;
		}
		input.shrink(1);
		putReturn(container);
		fluidTank.fluid = holder;
		fluidTank.amount += FluidAmounts.BUCKET;
		setChanged();
	}

	/**
	 * One tick of the burn. The fuel turns into EU only when one burn tick's whole output fits in the buffer
	 * (R-NRG-11): the fuel is still in the tank, so pausing wastes nothing. Unless the machine on top waits for this
	 * heat; then the fuel goes into heat every tick, so the heat stays steady (the fuel generator's rule, MOD-988).
	 */
	private int burn(Level level, BlockPos pos) {
		LiquidFuel fuel = currentFuel();
		if (fuel == null || fluidTank.amount <= 0) {
			return 0;
		}
		long room = energy.getCapacity() - energy.getAmount();
		if (room < effectiveEuPerTick() && !fireHeat.wantedAbove(level, pos)) {
			return 0;
		}
		LiquidFuel.Payment payment = LiquidFuel.payTick(burnDebt, LiquidFuel.burnTicksPerBucket());
		burnDebt = payment.debt();
		long drained = Math.min(fluidTank.amount, payment.mb());
		fluidTank.amount -= drained;
		if (fluidTank.amount <= 0) {
			fluidTank.amount = 0;
			fluidTank.fluid = FluidHolder.EMPTY;
		}
		if (energy.countersEnabled()) {
			fuelBurnt.burn(1, LiquidFuel.burnTicksPerBucket());
		}
		countSoot(fuel, drained);
		setChanged();
		if (level instanceof ServerLevel serverLevel) {
			DieselAdvancements.fuelBurnt(serverLevel, this);
		}
		return fuel.euPerTick();
	}

	/**
	 * Count {@code mb} of {@code fuel} burnt and leave one soot in {@link #SOOT_SLOT} for every
	 * {@link LiquidFuel#bucketsPerSoot} buckets of it. A full slot loses the soot and stops nothing, as the fuel
	 * generator's ash and the geothermal generator's shavings do. The count is kept in mB of whatever burnt, so a tank
	 * that changes fuel carries the part over at the next fuel's rate.
	 */
	private void countSoot(LiquidFuel fuel, long mb) {
		if (mb <= 0) {
			return;
		}
		long perSoot = fuel.bucketsPerSoot() * FluidAmounts.BUCKET;
		sootMb += mb;
		ItemStack soot = new ItemStack(ModContent.SOOT.get());
		while (sootMb >= perSoot) {
			sootMb -= perSoot;
			if (canOutput(SOOT_SLOT, soot)) {
				addOutput(SOOT_SLOT, soot.copy());
			}
		}
	}

	/** The line's draw is measured only while the statistics chip is in, as on the other fuel generators. */
	private void measureDraw() {
		if (energy.countersEnabled()) {
			drawMeter.tick(energy.getTotalEnergyOut());
		} else {
			drawMeter.reset();
		}
	}

	/** Whether fuel burned on the last tick: the generator is a heat source for the machine on top. */
	public boolean isBurning() {
		return fireHeat.isBurning();
	}

	@Override
	public FireHeat fireHeat() {
		return fireHeat;
	}

	/**
	 * How long the fuel lasts at the line's real draw (the fuel generator's rule, {@link FuelRuntime#ticksLeft}), for
	 * the statistics snapshot; {@code null} without the statistics chip. The fuel still to come is the tank and the
	 * fuel buckets or capsules in the input slot that the tank will take, all burning at the output of the fuel in the
	 * tank (or in the slot, with an empty tank).
	 */
	@Override
	public FuelRuntime.@Nullable Readout fuelReadout() {
		if (!energy.countersEnabled()) {
			return null;
		}
		ItemStack input = items.get(INPUT_SLOT);
		Fluid filler = fillerFluid(input);
		LiquidFuel fuel = currentFuel();
		long mb = fluidTank.amount;
		if (filler != Fluids.EMPTY && (fuel == null || fluidTank.fluid.is(filler))
				&& canReturn(emptyContainer(input))) {
			mb += FluidAmounts.BUCKET * input.getCount();
			if (fuel == null) {
				fuel = fuelOf(filler);
			}
		}
		int mechanical = fuel == null ? 0 : fuel.euPerTick();
		int euPerTick = mechanical <= 0 ? 0 : Math.max(1, Math.round(mechanical * Config.globalEuRateMultiplier));
		long fuelTicks = mb * LiquidFuel.burnTicksPerBucket() / FluidAmounts.BUCKET;
		DrawMeter.Window draw = drawMeter.window();
		long ticksLeft = FuelRuntime.ticksLeft(fuelTicks, euPerTick, energy.getAmount(), draw.eu(), draw.ticks());
		return new FuelRuntime.Readout(ticksLeft, draw.eu(), draw.ticks(), euPerTick, FuelRuntime.Kind.FUEL);
	}

	/** The EU the burnt fuel really put in the buffer: every EU this generator makes comes from its fuel. */
	@Override
	protected void onCredited(Level level, long credited) {
		if (energy.countersEnabled()) {
			fuelBurnt.addEu(credited);
		}
	}

	/** The burnt fuel for the statistics snapshot; {@code null} without the chip or before any burnt. */
	@Override
	public LavaBurnTally.@Nullable Shown lavaBurnt() {
		if (!energy.countersEnabled() || fuelBurnt.isEmpty()) {
			return null;
		}
		return fuelBurnt.shown();
	}

	/** The tally itself, for the gametests. */
	public LavaBurnTally fuelBurntTally() {
		return fuelBurnt;
	}

	/** Fuel burnt towards the next soot, in mB, for the gametests. */
	public long sootMb() {
		return sootMb;
	}

	/**
	 * The fuel a filler item carries: a fuel bucket, or a vacuum capsule holding fuel; {@link Fluids#EMPTY} for
	 * anything else, a lava bucket included.
	 */
	private static Fluid fillerFluid(ItemStack input) {
		if (input.isEmpty()) {
			return Fluids.EMPTY;
		}
		Fluid fluid = input.is(ModContent.FILLED_VACUUM_CAPSULE.get()) ? ItemFluid.get(input)
				: BucketFluids.content(input);
		return fuelOf(fluid) != null ? fluid : Fluids.EMPTY;
	}

	/** The empty container a filler leaves: an empty capsule for a capsule, an empty bucket otherwise. */
	private static ItemStack emptyContainer(ItemStack input) {
		return input.is(ModContent.FILLED_VACUUM_CAPSULE.get())
				? new ItemStack(ModContent.VACUUM_CAPSULE.get())
				: new ItemStack(Items.BUCKET);
	}

	/** Whether the output slot can accept one more {@code returned} container (empty slot or a matching stack). */
	private boolean canReturn(ItemStack returned) {
		ItemStack out = items.get(OUTPUT_SLOT);
		return out.isEmpty()
				|| (ItemStack.isSameItemSameComponents(out, returned) && out.getCount() < out.getMaxStackSize());
	}

	/** Place one {@code returned} container into the output slot (must have passed {@link #canReturn}). */
	private void putReturn(ItemStack returned) {
		ItemStack out = items.get(OUTPUT_SLOT);
		if (out.isEmpty()) {
			items.set(OUTPUT_SLOT, returned);
		} else {
			out.grow(1);
		}
	}

	/** A fuel bucket or capsule goes into the input slot, by hand or by automation; the rest only the machine fills. */
	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return slot == INPUT_SLOT && fillerFluid(stack) != Fluids.EMPTY;
	}

	/** Automation takes the soot and nothing else; the empty-container slot keeps the geothermal generator's rule. */
	@Override
	protected boolean isOutputSlot(int slot) {
		return slot == SOOT_SLOT;
	}

	/** GUI sync channels: the base four, then the fuel in the tank as a fluid registry id. */
	public enum Channel { ENERGY, CAPACITY, PROGRESS, MAX_PROGRESS, FLUID_ID }

	/** Width of {@link #getDataAccess()}, which the menu's client stub sizes itself from. */
	public static final int DATA_COUNT = Channel.values().length;

	/** The {@link Channel#FLUID_ID} of an empty tank. */
	public static final int FLUID_ID_NONE = FluidTank.FLUID_ID_NONE;

	@Override
	protected SyncChannels createChannels() {
		return channels(Channel.class)
				.read(Channel.FLUID_ID, fluidTank::fluidSyncId)
				.build();
	}

	@Override
	public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
		return new DieselGeneratorMenu(syncId, inventory, this,
				ContainerLevelAccess.create(getLevel(), getBlockPos()));
	}

	// --- item-form fuel: the generator drops with its fuel, the portable-tank pattern ---

	/**
	 * The fuel this generator holds, on the dropped item as the portable tank's contents. The EU charge stays
	 * behind (the coal generator's rule); an empty generator gets no component and keeps stacking like a fresh one.
	 */
	@Override
	protected void collectImplicitComponents(DataComponentMap.Builder builder) {
		super.collectImplicitComponents(builder);
		if (fluidTank.amount > 0 && !fluidTank.fluid.isEmpty()) {
			builder.set(ModDataComponents.FLUID_TANK_CONTENTS.get(), new FluidTankContents(
					BuiltInRegistries.FLUID.wrapAsHolder(fluidTank.fluid.fluid()), fluidTank.amount));
			// A generator holding fuel must not stack with an empty one (same rule as the portable tank).
			builder.set(DataComponents.MAX_STACK_SIZE, 1);
		}
	}

	/**
	 * Put the carried fuel back, up to the most this generator can ever hold ({@link #CISTERN_TANK_CAPACITY}): a
	 * cistern that dropped apart on the break leaves the tank over its plain capacity until it burns down. Anything
	 * the generator does not burn is dropped rather than kept.
	 */
	@Override
	protected void applyImplicitComponents(DataComponentGetter getter) {
		super.applyImplicitComponents(getter);
		FluidTankContents contents = getter.get(ModDataComponents.FLUID_TANK_CONTENTS.get());
		if (contents == null || fuelOf(contents.fluid().value()) == null) {
			fluidTank.amount = 0;
			fluidTank.fluid = FluidHolder.EMPTY;
		} else {
			fluidTank.fluid = FluidHolder.of(contents.fluid().value());
			fluidTank.amount = Math.min(CISTERN_TANK_CAPACITY, contents.amount());
		}
		this.progress = (int) fluidTank.amount;
		setChanged();
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		fluidTank.save(output, KEY_TANK);
		if (burnDebt > 0) {
			output.putLong(KEY_BURN_DEBT, burnDebt);
		}
		if (sootMb > 0) {
			output.putLong(KEY_SOOT_MB, sootMb);
		}
		if (fuelBurnt.mb() > 0L || fuelBurnt.eu() > 0L) {
			output.putLong(KEY_FUEL_BURNT_MB, fuelBurnt.mb());
			output.putLong(KEY_FUEL_EU, fuelBurnt.eu());
		}
	}

	@Override
	protected void loadMachineData(ValueInput input) {
		super.loadMachineData(input);
		// The tank is sized for the cistern, so a cistern's fuel survives the load before the chip is read back.
		fluidTank.load(input, KEY_TANK);
		burnDebt = Math.max(0L, input.getLongOr(KEY_BURN_DEBT, 0L));
		sootMb = Math.max(0L, input.getLongOr(KEY_SOOT_MB, 0L));
		fuelBurnt.restore(input.getLongOr(KEY_FUEL_BURNT_MB, 0L), input.getLongOr(KEY_FUEL_EU, 0L));
	}
}
