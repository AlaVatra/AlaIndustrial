package dev.alaindustrial.gametest;

import static dev.alaindustrial.gametest.AlaGameTestHelper.drive;
import static dev.alaindustrial.gametest.ReactorAdvancementScenarios.earned;

import dev.alaindustrial.Config;
import dev.alaindustrial.advancement.DieselMilestone;
import dev.alaindustrial.block.entity.DieselGeneratorBlockEntity;
import dev.alaindustrial.block.entity.WorldHeatSources;
import dev.alaindustrial.core.energy.EnergyTransactions;
import dev.alaindustrial.core.environment.FuelRuntime;
import dev.alaindustrial.core.environment.GeneratorConfig;
import dev.alaindustrial.core.fluid.FluidAmounts;
import dev.alaindustrial.core.fluid.FluidHolder;
import dev.alaindustrial.core.heat.HeatSource;
import dev.alaindustrial.item.fluid.FluidTankContents;
import dev.alaindustrial.item.fluid.ItemFluid;
import dev.alaindustrial.item.fluid.VanillaBucketDeposit;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.registry.ModDataComponents;
import dev.alaindustrial.stats.PlayerModStats;
import dev.alaindustrial.stats.PlayerStatsStore;
import dev.alaindustrial.stats.PlayerStatsTracker;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The diesel generator (MOD-261) on every loader: three liquid fuels at three outputs, lava and water refused, a
 * full buffer pauses the burn, buckets and capsules give their container back, the fuel survives a reload and a
 * break, soot by the bucket, the cistern chip, the statistics chip, heat for the machine on top and the advancement
 * chain. Numbers come from the config, never from the class under test.
 */
public final class DieselGeneratorScenarios {

	/** This class's world gametests for every loader (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(DieselGeneratorScenarios::threeFuelsMakeTheirOwnOutput,
						"mod261_three_fuels_make_their_own_output").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::lavaAndWaterAreRefused,
						"mod261_lava_and_water_are_refused").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::fullBufferBurnsNothing,
						"mod261_full_buffer_burns_nothing").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::bucketAndCapsuleGiveTheirContainerBack,
						"mod261_bucket_and_capsule_give_their_container_back").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::fuelSurvivesASaveAndLoad,
						"mod261_fuel_survives_a_save_and_load").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::brokenGeneratorKeepsItsFuel,
						"mod261_broken_generator_keeps_its_fuel").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::sootFollowsTheFuel,
						"mod261_soot_follows_the_fuel").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::cisternDoublesTheTank,
						"mod261_cistern_doubles_the_tank").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::statisticsCountTheFuelAndHowLongItLasts,
						"mod261_statistics_count_the_fuel_and_how_long_it_lasts").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::burningGeneratorHeatsAtLevelOne,
						"mod261_burning_generator_heats_at_level_one").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::firstFuelGoesToTheOwner,
						"mod261_first_fuel_goes_to_the_owner").ticks(20, 40),
				RosterEntry.of(DieselGeneratorScenarios::fuelMillionCountsCareerEuFromDiesel,
						"mod261_fuel_million_counts_career_eu_from_diesel").ticks(20, 40));

		private Roster() {}
	}

	private DieselGeneratorScenarios() {}

	private static final BlockPos GEN = new BlockPos(1, 2, 1);
	private static final BlockPos TARGET = new BlockPos(3, 2, 1);
	private static final List<BlockPos> SPOTS = List.of(
			new BlockPos(1, 2, 1), new BlockPos(3, 2, 1), new BlockPos(5, 2, 1));
	private static final int CISTERN_ARM = 1;
	private static final int STATS_ARM = 2;

	/**
	 * @implements MOD-261 — diesel, fuel oil and biofuel each make their configured EU/t, a burn tick costs the
	 *     configured share of a bucket, and diesel is worth the most
	 */
	public static void threeFuelsMakeTheirOwnOutput(GameTestHelper helper) {
		Fluid[] fuels = {ModContent.DIESEL.get(), ModContent.FUEL_OIL.get(), ModContent.BIOFUEL.get()};
		int[] rates = {GeneratorConfig.dieselEuPerTick, GeneratorConfig.fuelOilEuPerTick,
				GeneratorConfig.biofuelEuPerTick};
		long[] made = new long[3];
		for (int i = 0; i < 3; i++) {
			DieselGeneratorBlockEntity gen = place(helper, SPOTS.get(i));
			fill(gen, fuels[i], 1);
			drive(gen, helper, 1);
			made[i] = gen.getEnergyStorage().getAmount();
			long expected = Math.max(1, Math.round(rates[i] * Config.globalEuRateMultiplier));
			helper.assertTrue(made[i] == expected, "fuel " + i + " made " + made[i] + " EU, the config says "
					+ expected);
			long cost = FluidAmounts.BUCKET / Math.max(1, GeneratorConfig.dieselGeneratorBurnTicks);
			helper.assertTrue(gen.fluidTank.amount == FluidAmounts.BUCKET - cost,
					"fuel " + i + " left " + gen.fluidTank.amount + " mB after one tick");
		}
		helper.assertTrue(made[0] > made[2] && made[2] > made[1],
				"diesel must beat biofuel and biofuel fuel oil: " + made[0] + " " + made[2] + " " + made[1]);
		helper.succeed();
	}

	/**
	 * @implements MOD-261 — lava and water go nowhere: not through a pipe, not by a shift-click with a bucket, not
	 *     from the input slot; the generator makes nothing from them
	 */
	public static void lavaAndWaterAreRefused(GameTestHelper helper) {
		DieselGeneratorBlockEntity gen = place(helper, GEN);
		helper.assertTrue(pour(gen, Fluids.LAVA, FluidAmounts.BUCKET) == 0L, "a pipe pushed lava in");
		helper.assertTrue(pour(gen, Fluids.WATER, FluidAmounts.BUCKET) == 0L, "a pipe pushed water in");
		helper.assertTrue(!gen.canPlaceItem(DieselGeneratorBlockEntity.INPUT_SLOT, new ItemStack(Items.LAVA_BUCKET)),
				"the input slot takes a lava bucket");
		helper.assertTrue(gen.canPlaceItem(DieselGeneratorBlockEntity.INPUT_SLOT,
				new ItemStack(ModContent.DIESEL_BUCKET.get())), "the input slot refuses a diesel bucket");

		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		player.setShiftKeyDown(true);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LAVA_BUCKET));
		VanillaBucketDeposit.tryDeposit(helper.getLevel(), player, InteractionHand.MAIN_HAND, hitTop(helper, GEN));
		helper.assertTrue(player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.LAVA_BUCKET),
				"the lava bucket was emptied into the diesel generator");

		gen.setItem(DieselGeneratorBlockEntity.INPUT_SLOT, new ItemStack(Items.LAVA_BUCKET));
		drive(gen, helper, 3);
		helper.assertTrue(gen.fluidTank.amount == 0L && gen.getEnergyStorage().getAmount() == 0L,
				"lava in the slot became " + gen.fluidTank.amount + " mB and " + gen.getEnergyStorage().getAmount()
						+ " EU");
		helper.assertTrue(gen.getItem(DieselGeneratorBlockEntity.INPUT_SLOT).is(Items.LAVA_BUCKET),
				"the lava bucket left the input slot");
		helper.succeed();
	}

	/** @implements MOD-261 — with no room for a tick's output the fuel stays in the tank (R-NRG-11) */
	public static void fullBufferBurnsNothing(GameTestHelper helper) {
		DieselGeneratorBlockEntity gen = place(helper, GEN);
		fill(gen, ModContent.DIESEL.get(), 2);
		gen.getEnergyStorage().setAmountUntracked(gen.getEnergyStorage().getCapacity());
		drive(gen, helper, 5);
		helper.assertTrue(gen.fluidTank.amount == 2 * FluidAmounts.BUCKET,
				"a full buffer burnt fuel: the tank holds " + gen.fluidTank.amount);
		helper.assertTrue(!gen.isBurning(), "a generator with a full buffer reports it burns");
		helper.assertTrue(gen.getEnergyStorage().getCapacity() == GeneratorConfig.dieselGeneratorBuffer,
				"the buffer is " + gen.getEnergyStorage().getCapacity() + ", the config says "
						+ GeneratorConfig.dieselGeneratorBuffer);
		helper.succeed();
	}

	/**
	 * @implements MOD-261 — a fuel bucket in the slot gives an empty bucket, a fuel capsule an empty capsule, a
	 *     shift-click with a bucket fills the tank; a second fuel waits while the tank holds another
	 */
	public static void bucketAndCapsuleGiveTheirContainerBack(GameTestHelper helper) {
		DieselGeneratorBlockEntity bucketGen = place(helper, SPOTS.get(0));
		bucketGen.setItem(DieselGeneratorBlockEntity.INPUT_SLOT, new ItemStack(ModContent.DIESEL_BUCKET.get()));
		bucketGen.getEnergyStorage().setAmountUntracked(bucketGen.getEnergyStorage().getCapacity());
		drive(bucketGen, helper, 1);
		helper.assertTrue(bucketGen.getItem(DieselGeneratorBlockEntity.INPUT_SLOT).isEmpty()
						&& bucketGen.getItem(DieselGeneratorBlockEntity.OUTPUT_SLOT).is(Items.BUCKET)
						&& bucketGen.fluidTank.amount == FluidAmounts.BUCKET,
				"a diesel bucket did not become a bucket of fuel and an empty bucket: tank "
						+ bucketGen.fluidTank.amount + " out "
						+ bucketGen.getItem(DieselGeneratorBlockEntity.OUTPUT_SLOT));

		bucketGen.setItem(DieselGeneratorBlockEntity.INPUT_SLOT, new ItemStack(ModContent.BIOFUEL_BUCKET.get()));
		drive(bucketGen, helper, 1);
		helper.assertTrue(bucketGen.getItem(DieselGeneratorBlockEntity.INPUT_SLOT).is(ModContent.BIOFUEL_BUCKET.get())
						&& bucketGen.fluidTank.fluid.is(ModContent.DIESEL.get()),
				"biofuel was poured onto diesel");

		DieselGeneratorBlockEntity capsuleGen = place(helper, SPOTS.get(1));
		ItemStack capsule = new ItemStack(ModContent.FILLED_VACUUM_CAPSULE.get());
		ItemFluid.set(capsule, ModContent.FUEL_OIL.get());
		capsuleGen.setItem(DieselGeneratorBlockEntity.INPUT_SLOT, capsule);
		capsuleGen.getEnergyStorage().setAmountUntracked(capsuleGen.getEnergyStorage().getCapacity());
		drive(capsuleGen, helper, 1);
		helper.assertTrue(capsuleGen.getItem(DieselGeneratorBlockEntity.OUTPUT_SLOT).is(ModContent.VACUUM_CAPSULE.get())
						&& capsuleGen.fluidTank.fluid.is(ModContent.FUEL_OIL.get())
						&& capsuleGen.fluidTank.amount == FluidAmounts.BUCKET,
				"a fuel oil capsule did not become fuel and an empty capsule");

		DieselGeneratorBlockEntity shiftGen = place(helper, SPOTS.get(2));
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		player.setShiftKeyDown(true);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.DIESEL_BUCKET.get()));
		InteractionResult result = VanillaBucketDeposit.tryDeposit(helper.getLevel(), player,
				InteractionHand.MAIN_HAND, hitTop(helper, SPOTS.get(2)));
		helper.assertTrue(result.consumesAction() && player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.BUCKET)
						&& shiftGen.fluidTank.amount == FluidAmounts.BUCKET,
				"a shift-click with a diesel bucket did not fill the tank: " + result + " tank "
						+ shiftGen.fluidTank.amount);
		helper.succeed();
	}

	/** @implements MOD-261 — the tank, the part-bucket towards the next soot and the fuel kind survive a reload */
	public static void fuelSurvivesASaveAndLoad(GameTestHelper helper) {
		DieselGeneratorBlockEntity gen = place(helper, GEN);
		fill(gen, ModContent.FUEL_OIL.get(), 7);
		drive(gen, helper, 3);
		long tank = gen.fluidTank.amount;
		long soot = gen.sootMb();
		var access = helper.getLevel().registryAccess();
		CompoundTag tag = gen.saveWithFullMetadata(access);
		DieselGeneratorBlockEntity copy = new DieselGeneratorBlockEntity(gen.getBlockPos(), gen.getBlockState());
		copy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, access, tag));
		helper.assertTrue(copy.fluidTank.amount == tank && copy.fluidTank.fluid.is(ModContent.FUEL_OIL.get())
						&& copy.sootMb() == soot && soot > 0L,
				"after a reload: tank " + copy.fluidTank.amount + " of " + tank + ", soot " + copy.sootMb() + " of "
						+ soot);
		helper.succeed();
	}

	/** @implements MOD-261 — a broken generator carries its fuel on the item and pours it back when placed */
	public static void brokenGeneratorKeepsItsFuel(GameTestHelper helper) {
		DieselGeneratorBlockEntity gen = place(helper, GEN);
		fill(gen, ModContent.BIOFUEL.get(), 6);
		ServerLevel level = helper.getLevel();
		BlockPos abs = helper.absolutePos(GEN);
		ServerPlayer breaker = AlaGameTestHelper.survivalPlayer(helper);
		breaker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
		if (!breaker.gameMode.destroyBlock(abs)) {
			helper.fail("the survival player could not break the generator");
			return;
		}
		ItemStack item = ItemStack.EMPTY;
		for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(2.0), e -> true)) {
			if (drop.getItem().is(ModContent.DIESEL_GENERATOR_ITEM.get())) {
				item = drop.getItem().copy();
			}
			drop.discard();
		}
		FluidTankContents carried = item.get(ModDataComponents.FLUID_TANK_CONTENTS.get());
		helper.assertTrue(carried != null && carried.amount() == 6 * FluidAmounts.BUCKET,
				"the dropped generator carries " + carried);

		helper.setBlock(TARGET.below(), Blocks.STONE);
		ServerPlayer placer = AlaGameTestHelper.survivalPlayer(helper);
		placer.setItemInHand(InteractionHand.MAIN_HAND, item);
		BlockPos support = helper.absolutePos(TARGET.below());
		InteractionResult placed = placer.gameMode.useItemOn(placer, level, placer.getMainHandItem(),
				InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false));
		helper.assertTrue(placed.consumesAction(), "the generator item did not place");
		DieselGeneratorBlockEntity restored = helper.getBlockEntity(TARGET, DieselGeneratorBlockEntity.class);
		helper.assertTrue(restored.fluidTank.amount == 6 * FluidAmounts.BUCKET
						&& restored.fluidTank.fluid.is(ModContent.BIOFUEL.get()),
				"the placed generator holds " + restored.fluidTank.amount + " mB of " + restored.fluidTank.fluid);
		helper.succeed();
	}

	/**
	 * @implements MOD-261 — one soot per configured buckets of each fuel: diesel every 4, fuel oil every 2, and a
	 *     full soot slot stops nothing
	 */
	public static void sootFollowsTheFuel(GameTestHelper helper) {
		long dieselStep = GeneratorConfig.dieselBucketsPerSoot * FluidAmounts.BUCKET;
		long oilStep = GeneratorConfig.fuelOilBucketsPerSoot * FluidAmounts.BUCKET;
		long tick = FluidAmounts.BUCKET / Math.max(1, GeneratorConfig.dieselGeneratorBurnTicks);

		DieselGeneratorBlockEntity diesel = place(helper, SPOTS.get(0));
		fill(diesel, ModContent.DIESEL.get(), 2);
		setSoot(diesel, oilStep - tick);
		drive(diesel, helper, 1);
		helper.assertTrue(diesel.getItem(DieselGeneratorBlockEntity.SOOT_SLOT).isEmpty(),
				"diesel left soot at a fuel oil step");
		setSoot(diesel, dieselStep - tick);
		drain(diesel);
		drive(diesel, helper, 1);
		helper.assertTrue(diesel.getItem(DieselGeneratorBlockEntity.SOOT_SLOT).is(ModContent.SOOT.get())
						&& diesel.getItem(DieselGeneratorBlockEntity.SOOT_SLOT).getCount() == 1,
				"diesel left no soot after " + GeneratorConfig.dieselBucketsPerSoot + " buckets");

		DieselGeneratorBlockEntity oil = place(helper, SPOTS.get(1));
		fill(oil, ModContent.FUEL_OIL.get(), 2);
		setSoot(oil, oilStep - tick);
		drive(oil, helper, 1);
		helper.assertTrue(oil.getItem(DieselGeneratorBlockEntity.SOOT_SLOT).is(ModContent.SOOT.get()),
				"fuel oil left no soot after " + GeneratorConfig.fuelOilBucketsPerSoot + " buckets");

		DieselGeneratorBlockEntity full = place(helper, SPOTS.get(2));
		fill(full, ModContent.FUEL_OIL.get(), 2);
		full.setItem(DieselGeneratorBlockEntity.SOOT_SLOT, new ItemStack(ModContent.SOOT.get(), 64));
		setSoot(full, oilStep - tick);
		drive(full, helper, 1);
		helper.assertTrue(full.getEnergyStorage().getAmount() > 0L
						&& full.getItem(DieselGeneratorBlockEntity.SOOT_SLOT).getCount() == 64,
				"a full soot slot stopped the generator or overflowed");
		helper.succeed();
	}

	/**
	 * @implements MOD-261 — the cistern chip doubles the tank (10 to 20 buckets) and stays in while the fuel is over
	 *     the plain tank
	 */
	public static void cisternDoublesTheTank(GameTestHelper helper) {
		DieselGeneratorBlockEntity gen = place(helper, GEN);
		long plain = pour(gen, ModContent.DIESEL.get(), 25 * FluidAmounts.BUCKET);
		helper.assertTrue(plain == DieselGeneratorBlockEntity.TANK_CAPACITY
						&& gen.fluidPort(Direction.NORTH).getCapacity() == 10 * FluidAmounts.BUCKET,
				"without the chip the tank took " + plain);
		ItemStack chip = new ItemStack(ModContent.CISTERN_CHIP.get());
		gen.setItem(gen.upgradeSlotStart() + CISTERN_ARM, chip);
		long more = pour(gen, ModContent.DIESEL.get(), 25 * FluidAmounts.BUCKET);
		helper.assertTrue(gen.hasCistern() && more == DieselGeneratorBlockEntity.TANK_CAPACITY
						&& gen.fluidTank.amount == 20 * FluidAmounts.BUCKET
						&& gen.fluidPort(Direction.NORTH).getCapacity() == 20 * FluidAmounts.BUCKET,
				"with the chip the tank holds " + gen.fluidTank.amount);
		helper.assertTrue(!gen.mayRemoveUpgrade(chip), "the cistern came out with 20 buckets in a 10-bucket tank");
		gen.fluidTank.amount = DieselGeneratorBlockEntity.TANK_CAPACITY;
		helper.assertTrue(gen.mayRemoveUpgrade(chip), "the cistern stays in with the tank back at 10 buckets");
		helper.succeed();
	}

	/**
	 * @implements MOD-261 — with the statistics chip the generator counts the fuel it burnt and the EU it gave, and
	 *     says how long the fuel lasts at the line's draw; without the chip it counts nothing
	 */
	public static void statisticsCountTheFuelAndHowLongItLasts(GameTestHelper helper) {
		DieselGeneratorBlockEntity gen = place(helper, GEN);
		fill(gen, ModContent.DIESEL.get(), 2);
		long draw = Math.round(GeneratorConfig.dieselEuPerTick * Config.globalEuRateMultiplier);
		drawEachTick(gen, helper, draw, 50);
		helper.assertTrue(gen.fuelBurntTally().isEmpty() && gen.fuelReadout() == null,
				"without the chip the generator counted fuel");

		gen.setItem(gen.upgradeSlotStart() + STATS_ARM, new ItemStack(ModContent.STATS_CHIP.get()));
		long tankStart = gen.fluidTank.amount;
		long generatedStart = gen.getEnergyStorage().getTotalEnergyGenerated();
		drawEachTick(gen, helper, draw, 200);
		long burnt = tankStart - gen.fluidTank.amount;
		helper.assertTrue(burnt > 0L && gen.fuelBurntTally().mb() == burnt,
				"counted " + gen.fuelBurntTally().mb() + " mB, the tank lost " + burnt);
		long generated = gen.getEnergyStorage().getTotalEnergyGenerated() - generatedStart;
		helper.assertTrue(gen.fuelBurntTally().eu() == generated,
				"the fuel gave " + gen.fuelBurntTally().eu() + " EU, the Generated counter grew by " + generated);
		FuelRuntime.Readout readout = gen.fuelReadout();
		helper.assertTrue(readout != null && readout.ticksLeft() > 0L && readout.euPerTick() == draw,
				"the generator does not say how long its fuel lasts: " + readout);
		helper.succeed();
	}

	/**
	 * @implements MOD-261 — a burning diesel generator heats the machine on top at level 1 (a campfire's worth); an
	 *     empty one heats nothing
	 */
	public static void burningGeneratorHeatsAtLevelOne(GameTestHelper helper) {
		BlockPos machine = GEN.above();
		DieselGeneratorBlockEntity gen = place(helper, GEN);
		drive(gen, helper, 1);
		helper.assertTrue(WorldHeatSources.resolve(helper.getLevel(), helper.absolutePos(machine)) == HeatSource.NONE,
				"an empty diesel generator heats");
		fill(gen, ModContent.DIESEL.get(), 1);
		drive(gen, helper, 1);
		HeatSource source = WorldHeatSources.resolve(helper.getLevel(), helper.absolutePos(machine));
		helper.assertTrue(source == HeatSource.DIESEL_GENERATOR && source.level() == 1,
				"a burning diesel generator gives " + source);
		helper.succeed();
	}

	/**
	 * @implements MOD-261 — "First Fuel" goes to the generator's owner when it burns liquid fuel, not before, and to
	 *     nobody else
	 */
	public static void firstFuelGoesToTheOwner(GameTestHelper helper) {
		ServerPlayer owner = AlaGameTestHelper.survivalPlayer(helper);
		ServerPlayer bystander = AlaGameTestHelper.survivalPlayer(helper);
		DieselGeneratorBlockEntity gen = place(helper, GEN);
		gen.setOwner(owner.getUUID(), "DieselOwner");
		drive(gen, helper, 1);
		helper.assertTrue(!earned(helper, owner, DieselMilestone.FIRST_FUEL.id()), "first_fuel before any fuel");
		fill(gen, ModContent.BIOFUEL.get(), 1);
		drive(gen, helper, 1);
		helper.assertTrue(earned(helper, owner, DieselMilestone.FIRST_FUEL.id()),
				"the owner's generator burnt fuel, no first_fuel");
		helper.assertTrue(!earned(helper, bystander, DieselMilestone.FIRST_FUEL.id()),
				"first_fuel went to a bystander");
		helper.assertTrue(!earned(helper, owner, DieselMilestone.FUEL_MILLION.id()),
				"one burn tick earned the million");
		helper.succeed();
	}

	/**
	 * @implements MOD-261 — the million is the owner's career EU from diesel generators: EU from another generator
	 *     does not count, the diesel generator's own production crossing the line does
	 */
	public static void fuelMillionCountsCareerEuFromDiesel(GameTestHelper helper) {
		ServerPlayer owner = AlaGameTestHelper.survivalPlayer(helper);
		var server = helper.getLevel().getServer();
		PlayerStatsTracker tracker = PlayerStatsTracker.get();
		tracker.flush(server);
		Identifier lava = BuiltInRegistries.BLOCK.getKey(ModContent.GEOTHERMAL_GENERATOR.get());
		Identifier diesel = BuiltInRegistries.BLOCK.getKey(ModContent.DIESEL_GENERATOR.get());
		tracker.recordProduction(server, owner.getUUID(), lava, 5L * DieselMilestone.FUEL_MILLION_EU);
		tracker.recordProduction(server, owner.getUUID(), diesel, DieselMilestone.FUEL_MILLION_EU - 1L);
		tracker.flush(server);
		helper.assertTrue(!earned(helper, owner, DieselMilestone.FUEL_MILLION.id()),
				"five million EU from lava and one short of a million from diesel earned fuel_million");

		DieselGeneratorBlockEntity gen = place(helper, GEN);
		gen.setOwner(owner.getUUID(), "DieselOwner");
		fill(gen, ModContent.DIESEL.get(), 1);
		drive(gen, helper, 1);
		tracker.flush(server);
		long fromDiesel = PlayerStatsStore.get(owner).producedByGenerator().getOrDefault(diesel, 0L);
		helper.assertTrue(fromDiesel >= DieselMilestone.FUEL_MILLION_EU,
				"the generator's burn did not reach the owner's career statistics: " + fromDiesel);
		helper.assertTrue(earned(helper, owner, DieselMilestone.FUEL_MILLION.id()),
				"a million EU from liquid fuel, no fuel_million");
		PlayerStatsStore.set(owner, PlayerModStats.EMPTY);
		helper.succeed();
	}

	private static DieselGeneratorBlockEntity place(GameTestHelper helper, BlockPos pos) {
		return AlaGameTestHelper.place(helper, pos, ModContent.DIESEL_GENERATOR.get(),
				DieselGeneratorBlockEntity.class);
	}

	private static void fill(DieselGeneratorBlockEntity gen, Fluid fuel, int buckets) {
		gen.fluidTank.fluid = FluidHolder.of(fuel);
		gen.fluidTank.amount = buckets * FluidAmounts.BUCKET;
	}

	private static void drain(DieselGeneratorBlockEntity gen) {
		gen.getEnergyStorage().setAmountUntracked(0L);
	}

	/** Set the fuel counted towards the next soot through the generator's own save format. */
	private static void setSoot(DieselGeneratorBlockEntity gen, long mb) {
		var access = gen.getLevel().registryAccess();
		CompoundTag tag = gen.saveCustomOnly(access);
		tag.putLong("SootMb", mb);
		gen.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, access, tag));
	}

	/** Push {@code fluid} in through the generator's own capability, as a pump would; returns what it took. */
	private static long pour(DieselGeneratorBlockEntity gen, Fluid fluid, long mb) {
		long[] taken = new long[1];
		EnergyTransactions.get().runCommitting(txn -> taken[0] = gen.fluidPort(Direction.NORTH)
				.insert(FluidHolder.of(fluid), mb, txn));
		return taken[0];
	}

	private static BlockHitResult hitTop(GameTestHelper helper, BlockPos pos) {
		BlockPos abs = helper.absolutePos(pos);
		return new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
	}

	/** Tick the generator {@code ticks} times, drawing {@code eu} out of it after each tick as a line would. */
	private static void drawEachTick(DieselGeneratorBlockEntity gen, GameTestHelper helper, long eu, int ticks) {
		for (int i = 0; i < ticks; i++) {
			drive(gen, helper, 1);
			EnergyTransactions.get().runCommitting(txn -> gen.getEnergyStorage().extract(eu, txn));
		}
	}
}
