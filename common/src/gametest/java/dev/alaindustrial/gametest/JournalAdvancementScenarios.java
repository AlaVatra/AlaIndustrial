package dev.alaindustrial.gametest;

import static dev.alaindustrial.gametest.EnergyScenarioSupport.driveWithNetwork;
import static dev.alaindustrial.gametest.ReactorAdvancementScenarios.assertEarned;
import static dev.alaindustrial.gametest.ReactorAdvancementScenarios.assertNotEarned;

import dev.alaindustrial.Config;
import dev.alaindustrial.Industrialization;
import dev.alaindustrial.block.HorizontalMachineBlock;
import dev.alaindustrial.block.entity.AlloySmelterBlockEntity;
import dev.alaindustrial.block.entity.AssemblerBlockEntity;
import dev.alaindustrial.block.entity.GeneratorBlockEntity;
import dev.alaindustrial.block.entity.MaceratorBlockEntity;
import dev.alaindustrial.block.entity.MachineBlockEntity;
import dev.alaindustrial.block.entity.StorageModuleBlockEntity;
import dev.alaindustrial.block.entity.WaterMillBlockEntity;
import dev.alaindustrial.core.machine.MachineRates;
import dev.alaindustrial.item.assembler.AssemblyBlueprintItem;
import dev.alaindustrial.item.assembler.BlueprintPattern;
import dev.alaindustrial.item.tool.WrenchDismantle;
import dev.alaindustrial.registry.ModContent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * The advancements the Engineer's Journal credits (MOD-1048): every deed of {@code journal_milestone} is done by a real
 * machine and reaches the player who placed it, and what only looks like the deed awards nobody.
 */
public final class JournalAdvancementScenarios {

	/** The scenarios of this part (MOD-713): the gametest lanes register them from here. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(JournalAdvancementScenarios::everyNewAdvancementIsLoaded,
						"mod1048_every_new_advancement_is_loaded").ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::itemsInTheInventoryAward,
						"mod1048_items_in_the_inventory_award").ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::cableAwardsTheMachineOwner,
						"mod1048_cable_awards_the_machine_owner").ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::directContactIsNotACable,
						"mod1048_direct_contact_is_not_a_cable").ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::aStoreFilledByCableIsNotAMachine,
						"mod1048_store_filled_by_cable_is_not_a_machine").ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::nightShiftNeedsDarkAndAStore,
						"mod1048_night_shift_needs_dark_and_a_store").ticks(20, 40).sky(),
				RosterEntry.of(JournalAdvancementScenarios::crushingOreCountsAndAnIngotDoesNot,
						"mod1048_crushing_ore_counts_and_an_ingot_does_not").ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::alloyIngotAwards, "mod1048_alloy_ingot_awards")
						.ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::chargedCesuAwards, "mod1048_charged_cesu_awards")
						.ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::finishedAssemblyAwards, "mod1048_finished_assembly_awards")
						.ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::wrenchAwardsOnlyForOurBlocks,
						"mod1048_wrench_awards_only_for_our_blocks").ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::waterMillAwardsFreePower,
						"mod1048_free_power_only_from_free_sources").ticks(20, 40),
				RosterEntry.of(JournalAdvancementScenarios::firstOpeningOfALabChestAwards,
						"mod1048_first_opening_of_a_lab_chest_awards").ticks(20, 40));

		private Roster() {}
	}

	private static final BlockPos SOURCE = new BlockPos(1, 2, 1);
	private static final BlockPos CABLE = new BlockPos(2, 2, 1);
	private static final BlockPos MACHINE = new BlockPos(3, 2, 1);

	private JournalAdvancementScenarios() {}

	private static <T extends MachineBlockEntity> T owned(T machine, ServerPlayer owner) {
		machine.setOwner(owner.getUUID(), owner.getName().getString());
		return machine;
	}

	private static MachineBlockEntity owned(GameTestHelper helper, BlockPos pos, Block block, ServerPlayer owner) {
		return owned(AlaGameTestHelper.place(helper, pos, block), owner);
	}

	/** A charged Battery Box at {@link #SOURCE} whose output face looks east, at the cable or the machine. */
	private static void chargedBox(GameTestHelper helper) {
		helper.setBlock(SOURCE, ModContent.BATTERY_BOX.get().defaultBlockState()
				.setValue(HorizontalMachineBlock.FACING, Direction.WEST));
		helper.getBlockEntity(SOURCE, MachineBlockEntity.class).getEnergyStorage().setAmountUntracked(4_000L);
	}

	private static void loadOre(MachineBlockEntity macerator, Item input) {
		macerator.setItem(MaceratorBlockEntity.INPUT_SLOT, new ItemStack(input));
	}

	/** Long enough for one macerator operation and its start, never for two inputs: there is only one. */
	private static int crushTicks() {
		return 2 * MachineRates.duration(Config.maceratorDuration, Config.globalMachineSpeedMultiplier) + 20;
	}

	/**
	 * A file the game refused to read is simply absent, so this names each one.
	 *
	 * @implements MOD-1048 the advancements the journal's items ask for exist on every loader
	 */
	public static void everyNewAdvancementIsLoaded(GameTestHelper helper) {
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		for (String id : List.of("wooden_gear", "first_plate", "machine_casing", "free_power", "cable_power",
				"wrench_work", "night_shift", "first_alloy", "sulfur", "advanced_circuit", "advanced_casing",
				"gold_cable", "mv_storage", "assembler_work", "mv_goal", "abandoned_lab", "ala_town")) {
			assertNotEarned(helper, player, id, "to a player who did nothing");
		}
		helper.succeed();
	}

	/** @implements MOD-1048 materials are credited by the item in the inventory, any plate and any of the two goals */
	public static void itemsInTheInventoryAward(GameTestHelper helper) {
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		for (ItemLike item : List.of(ModContent.WOODEN_GEAR.get(), ModContent.BRONZE_PLATE.get(),
				ModContent.MACHINE_CASING.get(), ModContent.SULFUR_DUST.get(), ModContent.ADVANCED_CIRCUIT.get(),
				ModContent.ADVANCED_MACHINE_CASING.get(), ModContent.GOLD_CABLE.get().asItem(),
				ModContent.ESCALATOR_DRIVE_MV.get().asItem())) {
			player.getInventory().add(new ItemStack(item));
		}
		player.inventoryMenu.broadcastChanges();
		for (String id : List.of("wooden_gear", "first_plate", "machine_casing", "sulfur", "advanced_circuit",
				"advanced_casing", "gold_cable", "mv_goal")) {
			assertEarned(helper, player, id);
		}
		helper.succeed();
	}

	/** @implements MOD-1048 EU that came to a machine by cable is credited to the machine's owner */
	public static void cableAwardsTheMachineOwner(GameTestHelper helper) {
		ServerPlayer owner = AlaGameTestHelper.survivalPlayer(helper);
		chargedBox(helper);
		helper.setBlock(CABLE, ModContent.COPPER_CABLE.get());
		MachineBlockEntity machine = owned(helper, MACHINE, ModContent.MACERATOR.get(), owner);
		driveWithNetwork(helper, 10, SOURCE, CABLE, MACHINE);
		if (machine.getEnergyStorage().getAmount() <= 0) {
			helper.fail("fixture error: no EU reached the machine over the cable");
		}
		assertEarned(helper, owner, "cable_power");
		helper.succeed();
	}

	/** @implements MOD-1048 a source touching the machine feeds it without a cable, so the cable step stays open */
	public static void directContactIsNotACable(GameTestHelper helper) {
		ServerPlayer owner = AlaGameTestHelper.survivalPlayer(helper);
		chargedBox(helper);
		MachineBlockEntity machine = owned(helper, CABLE, ModContent.MACERATOR.get(), owner);
		driveWithNetwork(helper, 10, SOURCE, CABLE);
		if (machine.getEnergyStorage().getAmount() <= 0) {
			helper.fail("fixture error: the box did not feed the machine it touches");
		}
		assertNotEarned(helper, owner, "cable_power", "without a cable");
		helper.succeed();
	}

	/** @implements MOD-1048 a Battery Box charged over a cable is a store, not the first machine */
	public static void aStoreFilledByCableIsNotAMachine(GameTestHelper helper) {
		ServerPlayer owner = AlaGameTestHelper.survivalPlayer(helper);
		AlaGameTestHelper.place(helper, SOURCE, ModContent.GENERATOR.get()).getEnergyStorage()
				.setAmountUntracked(1_000L);
		helper.setBlock(CABLE, ModContent.COPPER_CABLE.get());
		helper.setBlock(MACHINE, ModContent.BATTERY_BOX.get().defaultBlockState()
				.setValue(HorizontalMachineBlock.FACING, Direction.WEST));
		MachineBlockEntity box = owned(helper.getBlockEntity(MACHINE, MachineBlockEntity.class), owner);
		driveWithNetwork(helper, 10, SOURCE, CABLE, MACHINE);
		if (box.getEnergyStorage().getAmount() <= 0) {
			helper.fail("fixture error: the box took no EU from the cable");
		}
		assertNotEarned(helper, owner, "cable_power", "for charging a store");
		helper.succeed();
	}

	/** @implements MOD-1048 the night shift: dark, an operation finished, and a store feeding the machine by cable */
	public static void nightShiftNeedsDarkAndAStore(GameTestHelper helper) {
		ServerPlayer byDay = AlaGameTestHelper.survivalPlayer(helper);
		ServerPlayer noStore = AlaGameTestHelper.survivalPlayer(helper);
		ServerPlayer owner = AlaGameTestHelper.survivalPlayer(helper);
		chargedBox(helper);
		helper.setBlock(CABLE, ModContent.COPPER_CABLE.get());
		MachineBlockEntity machine = owned(helper, MACHINE, ModContent.MACERATOR.get(), byDay);

		SolarPanelRig.setClearDay(helper);
		crushOne(helper, MACHINE, machine);
		assertNotEarned(helper, byDay, "night_shift", "in broad daylight");

		SolarPanelRig.setNight(helper);
		MachineBlockEntity alone = owned(helper, MACHINE.south(2), ModContent.MACERATOR.get(), noStore);
		alone.getEnergyStorage().setAmountUntracked(alone.getEnergyStorage().getCapacity());
		crushOne(helper, MACHINE.south(2), alone);
		assertNotEarned(helper, noStore, "night_shift", "with no store in sight");

		owned(machine, owner);
		crushOne(helper, MACHINE, machine);
		assertEarned(helper, owner, "night_shift");
		SolarPanelRig.setClearDay(helper);
		helper.succeed();
	}

	private static void crushOne(GameTestHelper helper, BlockPos at, MachineBlockEntity macerator) {
		macerator.setItem(MaceratorBlockEntity.OUTPUT_SLOT, ItemStack.EMPTY);
		loadOre(macerator, Items.RAW_IRON);
		driveWithNetwork(helper, crushTicks(), SOURCE, CABLE, at);
		if (macerator.getItem(MaceratorBlockEntity.OUTPUT_SLOT).isEmpty()) {
			helper.fail("fixture error: the macerator at " + at + " finished nothing");
		}
	}

	/** @implements MOD-1048 any raw metal counts for Into Dust, an ingot ground back into dust does not */
	public static void crushingOreCountsAndAnIngotDoesNot(GameTestHelper helper) {
		ServerPlayer grinder = AlaGameTestHelper.survivalPlayer(helper);
		ServerPlayer miner = AlaGameTestHelper.survivalPlayer(helper);
		MachineBlockEntity machine = owned(helper, MACHINE, ModContent.MACERATOR.get(), grinder);
		machine.getEnergyStorage().setAmountUntracked(machine.getEnergyStorage().getCapacity());
		loadOre(machine, Items.IRON_INGOT);
		AlaGameTestHelper.drive(machine, helper, crushTicks());
		if (machine.getItem(MaceratorBlockEntity.OUTPUT_SLOT).isEmpty()) {
			helper.fail("fixture error: the ingot was not ground");
		}
		assertNotEarned(helper, grinder, "dust_to_dust", "for grinding an ingot");

		owned(machine, miner);
		machine.setItem(MaceratorBlockEntity.OUTPUT_SLOT, ItemStack.EMPTY);
		machine.getEnergyStorage().setAmountUntracked(machine.getEnergyStorage().getCapacity());
		loadOre(machine, ModContent.RAW_TIN.get());
		AlaGameTestHelper.drive(machine, helper, crushTicks());
		assertEarned(helper, miner, "dust_to_dust");
		helper.succeed();
	}

	/** @implements MOD-1048 the first alloy is an ingot the owner's Alloy Smelter made */
	public static void alloyIngotAwards(GameTestHelper helper) {
		ServerPlayer owner = AlaGameTestHelper.survivalPlayer(helper);
		MachineBlockEntity smelter = owned(helper, MACHINE, ModContent.ALLOY_SMELTER.get(), owner);
		smelter.setItem(AlloySmelterBlockEntity.INPUT_SLOT_0, new ItemStack(Items.COPPER_INGOT, 3));
		smelter.setItem(AlloySmelterBlockEntity.INPUT_SLOT_1, new ItemStack(ModContent.TIN_INGOT.get()));
		for (int i = 0; i < 1_200 && smelter.getItem(AlloySmelterBlockEntity.OUTPUT_SLOT).isEmpty(); i++) {
			assertNotEarned(helper, owner, "first_alloy", "before the alloy came out");
			smelter.getEnergyStorage().setAmountUntracked(smelter.getEnergyStorage().getCapacity());
			AlaGameTestHelper.drive(smelter, helper, 1);
		}
		assertEarned(helper, owner, "first_alloy");
		helper.succeed();
	}

	/** @implements MOD-1048 a placed Reinforced Energy Storage counts once it holds EU, not when it is put down */
	public static void chargedCesuAwards(GameTestHelper helper) {
		ServerPlayer owner = AlaGameTestHelper.survivalPlayer(helper);
		MachineBlockEntity cesu = owned(helper, MACHINE, ModContent.CESU.get(), owner);
		AlaGameTestHelper.drive(cesu, helper, 2);
		assertNotEarned(helper, owner, "mv_storage", "for an empty store");
		cesu.getEnergyStorage().setAmountUntracked(1L);
		AlaGameTestHelper.drive(cesu, helper, 1);
		assertEarned(helper, owner, "mv_storage");
		helper.succeed();
	}

	/** @implements MOD-1048 the assembler step is a finished craft */
	public static void finishedAssemblyAwards(GameTestHelper helper) {
		ServerPlayer owner = AlaGameTestHelper.survivalPlayer(helper);
		MachineBlockEntity assembler = owned(helper, MACHINE, ModContent.ASSEMBLER.get(), owner);
		assembler.getEnergyStorage().setAmountUntracked(assembler.getEnergyStorage().getCapacity());
		List<ItemStack> cells = new ArrayList<>(Collections.nCopies(BlueprintPattern.GRID_SIZE, ItemStack.EMPTY));
		cells.set(0, new ItemStack(Items.OAK_PLANKS));
		cells.set(3, new ItemStack(Items.OAK_PLANKS));
		assembler.setItem(AssemblerBlockEntity.BLUEPRINT_SLOT_START, AssemblyBlueprintItem.record(
				new ItemStack(ModContent.ASSEMBLY_BLUEPRINT.get()), BlueprintPattern.of(cells)));
		int ticks = 2 * MachineRates.duration(Config.assemblerDuration, Config.globalMachineSpeedMultiplier) + 4;
		AlaGameTestHelper.drive(assembler, helper, ticks);
		assertNotEarned(helper, owner, "assembler_work", "with nothing to assemble from");

		helper.setBlock(CABLE, ModContent.STORAGE_MODULE.get());
		helper.getBlockEntity(CABLE, StorageModuleBlockEntity.class).setItem(0, new ItemStack(Items.OAK_PLANKS, 2));
		AlaGameTestHelper.drive(assembler, helper, ticks);
		assertEarned(helper, owner, "assembler_work");
		helper.succeed();
	}

	/** @implements MOD-1048 the wrench step is one of our blocks taken down; a refused vanilla block is nothing */
	public static void wrenchAwardsOnlyForOurBlocks(GameTestHelper helper) {
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		ItemStack wrench = new ItemStack(ModContent.WRENCH.get());
		helper.setBlock(SOURCE, Blocks.STONE);
		WrenchDismantle.dismantle(helper.getLevel(), helper.absolutePos(SOURCE), player, wrench);
		assertNotEarned(helper, player, "wrench_work", "for a vanilla block");
		helper.setBlock(CABLE, ModContent.COPPER_CABLE.get());
		WrenchDismantle.dismantle(helper.getLevel(), helper.absolutePos(CABLE), player, wrench);
		assertEarned(helper, player, "wrench_work");
		helper.succeed();
	}

	/** @implements MOD-1048 the first EU of a water mill awards its owner; a burning generator's EU does not */
	public static void waterMillAwardsFreePower(GameTestHelper helper) {
		ServerPlayer stoker = AlaGameTestHelper.survivalPlayer(helper);
		MachineBlockEntity generator = owned(helper, MACHINE.south(2), ModContent.GENERATOR.get(), stoker);
		generator.setItem(GeneratorBlockEntity.FUEL_SLOT, new ItemStack(Items.COAL));
		AlaGameTestHelper.drive(generator, helper, 5);
		if (generator.getEnergyStorage().getAmount() <= 0) {
			helper.fail("fixture error: the generator made nothing");
		}
		assertNotEarned(helper, stoker, "free_power", "for burning coal");

		ServerPlayer owner = AlaGameTestHelper.survivalPlayer(helper);
		MachineBlockEntity mill = owned(helper, SOURCE, ModContent.WATER_MILL.get(), owner);
		helper.setBlock(SOURCE.north().below(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
		AlaGameTestHelper.drive(mill, helper, 5);
		assertNotEarned(helper, owner, "free_power", "before the mill had a wheel");
		mill.setItem(WaterMillBlockEntity.WHEEL_SLOT, new ItemStack(ModContent.WATER_MILL_WHEEL.get()));
		AlaGameTestHelper.drive(mill, helper, 5);
		assertEarned(helper, owner, "free_power");
		helper.succeed();
	}

	/** @implements MOD-1048 the lab is credited to whoever opens an untouched chest of it, never to the next one */
	public static void firstOpeningOfALabChestAwards(GameTestHelper helper) {
		ServerPlayer first = AlaGameTestHelper.survivalPlayer(helper);
		ServerPlayer second = AlaGameTestHelper.survivalPlayer(helper);
		helper.setBlock(SOURCE, Blocks.CHEST);
		ChestBlockEntity chest = helper.getBlockEntity(SOURCE, ChestBlockEntity.class);
		chest.setLootTable(ResourceKey.create(Registries.LOOT_TABLE,
				Industrialization.id("chests/abandoned_lab/common")));
		chest.unpackLootTable(first);
		chest.unpackLootTable(second);
		assertEarned(helper, first, "abandoned_lab");
		assertNotEarned(helper, second, "abandoned_lab", "for a chest already opened");
		helper.succeed();
	}
}
