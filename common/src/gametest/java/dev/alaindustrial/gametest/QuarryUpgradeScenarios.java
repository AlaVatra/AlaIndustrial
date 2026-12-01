package dev.alaindustrial.gametest;

import static dev.alaindustrial.gametest.QuarryDigScenarios.digUntilGone;
import static dev.alaindustrial.gametest.QuarryDigScenarios.pit;
import static dev.alaindustrial.gametest.QuarryDigScenarios.ready;
import static dev.alaindustrial.gametest.QuarryDigScenarios.withDigging;

import dev.alaindustrial.Config;
import dev.alaindustrial.block.entity.BlockBreakerBlockEntity;
import dev.alaindustrial.block.entity.QuarryControllerBlockEntity;
import dev.alaindustrial.block.entity.quarry.QuarryDrillBodies;
import dev.alaindustrial.block.entity.quarry.QuarryWorkStatus;
import dev.alaindustrial.core.structure.QuarryFrameScan;
import dev.alaindustrial.gametest.QuarryFrameScenarios.Rig;
import dev.alaindustrial.mixin.ExperienceOrbAccessor;
import dev.alaindustrial.registry.ModContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;

/**
 * Quarry 1.0 (MOD-952, owner's decisions 2026-11-29): the upgrade panel and its quarry module, the diamond bit, the
 * junk filter, the ores' experience, what falls loose in the pit, the price that never outgrows the buffer, the
 * redstone modes not covered by {@link QuarryLifeScenarios}, the drill's hurt, an ownerless controller and the
 * progress kept by a save. On the stage A rig with the controller ticked by hand ({@link QuarryDigScenarios}).
 */
public final class QuarryUpgradeScenarios {

	private QuarryUpgradeScenarios() {
	}

	/** Gametest roster entries for this scenario class (MOD-669). */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(QuarryUpgradeScenarios::theFortuneModuleTriplesThePrice, "quarry_up_fortune").ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::theSilkModuleKeepsTheBlock, "quarry_up_silk").ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::overclockerChipsBuySpeedWithEnergy, "quarry_up_overclock")
						.ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::theDiamondBitDrillsFaster, "quarry_up_diamond_bit").ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::theJunkFilterThrowsItsItemsAway, "quarry_up_junk_filter")
						.ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::anOresExperienceIsKeptAndGiven, "quarry_up_experience")
						.ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::whatFallsLooseIsGathered, "quarry_up_loose_items").ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::aPriceAboveTheBufferIsCapped, "quarry_up_price_ceiling")
						.ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::theOtherTwoRedstoneModes, "quarry_up_redstone_modes")
						.ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::theTurningHeadHurtsWhatStandsUnder, "quarry_up_drill_hurts")
						.ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::anOwnerlessControllerIsClaimed, "quarry_up_ownerless")
						.ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::progressSurvivesASave, "quarry_up_progress_saved").ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::aDrillInWaterStaysCool, "quarry_up_water_cools").ticks(40),
				RosterEntry.of(QuarryUpgradeScenarios::theCornersOfTheMainTowerLendThePorts,
						"quarry_up_tower_foot_ports").ticks(40));

		private Roster() {
		}
	}

	/** The rig's full buffer, the same as {@link QuarryDigScenarios}'s. */
	private static final long FULL = 40_000L;
	/** Drilling EU of one block of stone at the default knobs. */
	private static final long STONE_EU = 200L;

	/** A rig with one stone in the first cell of its pit, scanned and ready to dig. */
	private static Rig oneStone(GameTestHelper helper, Item... upgrades) {
		Rig rig = ready(helper);
		rig.set(pit(rig, 0), Blocks.STONE.defaultBlockState());
		QuarryControllerBlockEntity controller = rig.controller();
		for (int i = 0; i < upgrades.length; i++) {
			if (upgrades[i] != null) {
				controller.setItem(controller.upgradeSlotStart() + i, new ItemStack(upgrades[i]));
			}
		}
		rig.scanNow();
		return rig;
	}

	private static long spent(Rig rig) {
		return FULL - rig.controller().getEnergyStorage().getAmount();
	}

	private static int buffered(QuarryControllerBlockEntity controller, Item item) {
		int total = 0;
		for (int i = QuarryControllerBlockEntity.BUFFER_START; i < QuarryControllerBlockEntity.SLOT_COUNT; i++) {
			ItemStack stack = controller.getItem(i);
			if (stack.is(item)) {
				total += stack.getCount();
			}
		}
		return total;
	}

	/**
	 * With the fortune module in the panel's bottom arm a block of stone costs three times its plain price: above three
	 * drillings, below three plain operations.
	 *
	 * @implements MOD-952 — Quarry 1.0: the fortune module, energy x3
	 */
	public static void theFortuneModuleTriplesThePrice(GameTestHelper helper) {
		withDigging(() -> {
			Rig rig = oneStone(helper, null, null, null, ModContent.QUARRY_FORTUNE_MODULE.get());
			if (!digUntilGone(rig, pit(rig, 0))) {
				helper.fail("the stone was not dug: " + rig.controller().workStatus());
				return;
			}
			long spent = spent(rig);
			if (spent < 3 * STONE_EU || spent > 3 * (STONE_EU + 100)) {
				helper.fail("the fortune module must triple the operation's price, it cost " + spent + " EU");
				return;
			}
			rig.hold().release();
			helper.succeed();
		});
	}

	/**
	 * With the silk touch module stone comes out as stone, not cobblestone, for twice the price.
	 *
	 * @implements MOD-952 — Quarry 1.0: the silk touch module, energy x2
	 */
	public static void theSilkModuleKeepsTheBlock(GameTestHelper helper) {
		withDigging(() -> {
			Rig rig = oneStone(helper, null, null, null, ModContent.QUARRY_SILK_MODULE.get());
			QuarryControllerBlockEntity controller = rig.controller();
			if (!digUntilGone(rig, pit(rig, 0))) {
				helper.fail("the stone was not dug: " + controller.workStatus());
				return;
			}
			long spent = spent(rig);
			if (buffered(controller, Items.STONE) != 1 || buffered(controller, Items.COBBLESTONE) != 0
					|| spent < 2 * STONE_EU || spent > 2 * (STONE_EU + 100)) {
				helper.fail("silk touch must keep the stone for twice the price: stone "
						+ buffered(controller, Items.STONE) + ", cobblestone " + buffered(controller, Items.COBBLESTONE)
						+ ", " + spent + " EU");
				return;
			}
			rig.hold().release();
			helper.succeed();
		});
	}

	/**
	 * Three overclocker steps shorten the drilling to about half and make the operation cost about four times as much
	 * (each chip: time x0.8, energy x1.6).
	 *
	 * @implements MOD-952 — Quarry 1.0: the upgrade panel, overclocking bought with energy
	 */
	public static void overclockerChipsBuySpeedWithEnergy(GameTestHelper helper) {
		withDigging(() -> {
			Rig rig = oneStone(helper, null, ModContent.OVERCLOCKER_CHIP_III.get());
			QuarryControllerBlockEntity controller = rig.controller();
			int plain = Config.quarryStoneDrillTicks;
			int fast = controller.drillTicks(plain);
			if (controller.overclockerCount() != 3 || fast > plain * 0.6) {
				helper.fail("three chips must shorten the drilling to about half: " + controller.overclockerCount()
						+ " chips, " + fast + " of " + plain + " ticks");
				return;
			}
			if (!digUntilGone(rig, pit(rig, 0))) {
				helper.fail("the stone was not dug: " + controller.workStatus());
				return;
			}
			long spent = spent(rig);
			if (spent < 4 * STONE_EU || spent > 5 * (STONE_EU + 100)) {
				helper.fail("three chips must make the operation cost about four times as much, it cost " + spent);
				return;
			}
			rig.hold().release();
			helper.succeed();
		});
	}

	/**
	 * The diamond bit drills a quarter faster than the plain one.
	 *
	 * @implements MOD-952 — Quarry 1.0: the diamond drill bit
	 */
	public static void theDiamondBitDrillsFaster(GameTestHelper helper) {
		withDigging(() -> {
			Rig rig = oneStone(helper);
			QuarryControllerBlockEntity controller = rig.controller();
			int plain = controller.drillTicks(Config.quarryStoneDrillTicks);
			controller.setItem(QuarryControllerBlockEntity.BIT_SLOT,
					new ItemStack(ModContent.DIAMOND_QUARRY_DRILL_BIT.get()));
			int diamond = controller.drillTicks(Config.quarryStoneDrillTicks);
			if (diamond >= plain || !digUntilGone(rig, pit(rig, 0))) {
				helper.fail("the diamond bit must drill faster and dig: plain " + plain + ", diamond " + diamond
						+ ", status " + controller.workStatus());
				return;
			}
			rig.hold().release();
			helper.succeed();
		});
	}

	/**
	 * Cobblestone in a cell of the junk filter: the stone is dug and paid, and nothing of it lands in the buffer.
	 *
	 * @implements MOD-952 — Quarry 1.0: the junk filter
	 */
	public static void theJunkFilterThrowsItsItemsAway(GameTestHelper helper) {
		withDigging(() -> {
			Rig rig = ready(helper);
			rig.set(pit(rig, 0), Blocks.STONE.defaultBlockState());
			QuarryControllerBlockEntity controller = rig.controller();
			controller.extras.setFilterCell(4, new ItemStack(Items.COBBLESTONE, 12));
			rig.scanNow();
			if (!digUntilGone(rig, pit(rig, 0))) {
				helper.fail("the stone was not dug: " + controller.workStatus());
				return;
			}
			if (buffered(controller, Items.COBBLESTONE) != 0 || spent(rig) < STONE_EU
					|| controller.extras.filter().getItem(4).getCount() != 1) {
				helper.fail("the filtered cobblestone must not reach the buffer: " + buffered(controller,
						Items.COBBLESTONE) + " in it, " + spent(rig) + " EU spent");
				return;
			}
			rig.hold().release();
			helper.succeed();
		});
	}

	/**
	 * A diamond ore gives its experience to the controller; the screen's button hands it to a player.
	 *
	 * @implements MOD-952 — Quarry 1.0: the ores' experience is kept and given
	 */
	public static void anOresExperienceIsKeptAndGiven(GameTestHelper helper) {
		Rig rig = ready(helper);
		rig.set(pit(rig, 0), Blocks.DIAMOND_ORE.defaultBlockState());
		// The orbs the break pops are searched for in the same tick; in the tick the rig takes its chunks a search does
		// not see them yet (whatFallsLooseIsGathered), and NeoForge's lane went red on it once.
		helper.runAfterDelay(3, () -> withDigging(() -> {
			rig.scanNow();
			QuarryControllerBlockEntity controller = rig.controller();
			if (!digUntilGone(rig, pit(rig, 0))) {
				helper.fail("the ore was not dug: " + controller.workStatus());
				return;
			}
			int kept = controller.extras.experience();
			Player player = helper.makeMockPlayer(GameType.SURVIVAL);
			int before = player.totalExperience;
			if (kept <= 0 || !controller.giveExperience(player) || player.totalExperience - before != kept
					|| controller.extras.experience() != 0) {
				helper.fail("a diamond ore must leave experience to take: kept " + kept + ", the player got "
						+ (player.totalExperience - before));
				return;
			}
			rig.hold().release();
			helper.succeed();
		}));
	}

	/**
	 * An item lying in the pit by the tile (a torch knocked off a wall, a creature's drop) goes into the buffer with
	 * the tile's haul, and an orb lying there gives all it carries: a merged orb counts its value once per count.
	 *
	 * @implements MOD-952 — Quarry 1.0: what falls loose in the pit is gathered
	 */
	public static void whatFallsLooseIsGathered(GameTestHelper helper) {
		Rig rig = ready(helper);
		BlockPos first = pit(rig, 0);
		rig.set(first, Blocks.STONE.defaultBlockState());
		ItemEntity loose = new ItemEntity(rig.level(), first.getX() + 0.5, first.getY() + 1.2, first.getZ() + 0.5,
				new ItemStack(Items.TORCH, 3));
		rig.level().addFreshEntity(loose);
		// An orb the game merged from four: one entity, its value counted four times (MOD-822's reading).
		ExperienceOrb merged = new ExperienceOrb(rig.level(), first.getX() + 0.5, first.getY() + 1.2,
				first.getZ() + 0.5, 3);
		((ExperienceOrbAccessor) merged).alaindustrial$setCount(4);
		rig.level().addFreshEntity(merged);
		// An entity added in the rig's chunks this tick is not seen by a search until a tick on (QuarryLifeScenarios).
		helper.runAfterDelay(3, () -> withDigging(() -> {
			rig.scanNow();
			QuarryControllerBlockEntity controller = rig.controller();
			if (!digUntilGone(rig, first)) {
				helper.fail("the stone was not dug: " + controller.workStatus());
				return;
			}
			if (buffered(controller, Items.TORCH) != 3 || !loose.isRemoved()) {
				helper.fail("the loose torches must be gathered into the buffer, it holds "
						+ buffered(controller, Items.TORCH));
				return;
			}
			if (controller.extras.experience() != 12 || !merged.isRemoved()) {
				helper.fail("a merged orb of four times 3 must give 12 experience, the quarry kept "
						+ controller.extras.experience());
				return;
			}
			rig.hold().release();
			helper.succeed();
		}));
	}

	/**
	 * A block harder than a full buffer can pay for is still drilled, for the full buffer: a quarry never stands on
	 * NO_POWER forever with its buffer full.
	 *
	 * @implements MOD-952 — Quarry 1.0: the price of an operation never outgrows the buffer
	 */
	public static void aPriceAboveTheBufferIsCapped(GameTestHelper helper) {
		try (ConfigOverrides o = ConfigOverrides.sync().set("quarryDiggingEnabled", true)
				.set("quarryDrillEuPerHardness", 100_000)) {
			Rig rig = oneStone(helper);
			QuarryControllerBlockEntity controller = rig.controller();
			if (!digUntilGone(rig, pit(rig, 0))) {
				helper.fail("a tile dearer than the buffer must still be dug for a full buffer, it is "
						+ controller.workStatus());
				return;
			}
			rig.hold().release();
			helper.succeed();
		}
	}

	/**
	 * "Ignore" digs with a signal on the main tower; "only without a signal" stands with one and says so.
	 *
	 * @implements MOD-952 — redstone: three modes, a gametest on each
	 */
	public static void theOtherTwoRedstoneModes(GameTestHelper helper) {
		withDigging(() -> {
			Rig rig = ready(helper);
			BlockPos first = pit(rig, 0);
			BlockPos second = pit(rig, 2);
			rig.set(first, Blocks.STONE.defaultBlockState());
			rig.set(second, Blocks.STONE.defaultBlockState());
			QuarryControllerBlockEntity controller = rig.controller();
			// On top of the main tower: a tower block, in the rig's own chunks. The mode is set before the first scan:
			// switched in the middle of an operation, the quarry holds that operation where it is.
			BlockPos outside = rig.controllerPos().above(QuarryFrameScan.HEAD_LAYERS);
			rig.set(outside, Blocks.REDSTONE_BLOCK.defaultBlockState());
			controller.setRedstoneMode(BlockBreakerBlockEntity.RedstoneMode.WITHOUT_SIGNAL);
			rig.scanNow();
			if (digUntilGone(rig, first) || controller.workStatus() != QuarryWorkStatus.REDSTONE_STOPPED) {
				helper.fail("in the without-signal mode a signal must stand the quarry, it is "
						+ controller.workStatus());
				return;
			}
			rig.set(outside, Blocks.AIR.defaultBlockState());
			rig.scanNow();
			if (!digUntilGone(rig, first)) {
				helper.fail("with the signal gone the quarry must dig on, it is " + controller.workStatus());
				return;
			}
			rig.set(outside, Blocks.REDSTONE_BLOCK.defaultBlockState());
			controller.setRedstoneMode(BlockBreakerBlockEntity.RedstoneMode.IGNORE);
			rig.scanNow();
			if (!digUntilGone(rig, second)) {
				helper.fail("in the ignore mode a signal must not stand the quarry, it is " + controller.workStatus());
				return;
			}
			rig.hold().release();
			helper.succeed();
		});
	}

	/**
	 * The turning head hurts a creature standing in or just under it.
	 *
	 * @implements MOD-952 — damage to creatures under the drill head
	 */
	public static void theTurningHeadHurtsWhatStandsUnder(GameTestHelper helper) {
		Rig rig = ready(helper);
		BlockPos cell = pit(rig, 0);
		rig.set(cell.below(), Blocks.STONE.defaultBlockState());
		// Placed straight into the rig's level: the rig stands away from the helper's own structure.
		Cow cow = new Cow(EntityTypes.COW, rig.level());
		cow.setPos(cell.getX() + 0.5D, cell.getY(), cell.getZ() + 0.5D);
		rig.level().addFreshEntity(cow);
		float before = cow.getHealth();
		// An entity added in the rig's chunks this tick is not seen by a search until a tick on (QuarryLifeScenarios).
		helper.runAfterDelay(3, () -> {
			QuarryDrillBodies.hurtUnder(rig.level(), cow.getX(), (float) cow.getY() + 0.5F, cow.getZ());
			if (!(cow.getHealth() < before)) {
				helper.fail("a creature under the turning head must be hurt, its health is " + cow.getHealth()
						+ ", seen by a search " + rig.level().getEntitiesOfClass(Cow.class, cow.getBoundingBox()).size()
						+ ", alive " + cow.isAlive() + " at " + cow.position());
				return;
			}
			cow.discard();
			rig.hold().release();
			helper.succeed();
		});
	}

	/**
	 * A controller set by a machine has no owner and would stand on NO_OWNER for good: the first player to open it
	 * becomes its owner.
	 *
	 * @implements MOD-952 — Quarry 1.0: an ownerless controller is claimed by the first player who opens it
	 */
	public static void anOwnerlessControllerIsClaimed(GameTestHelper helper) {
		Rig rig = ready(helper);
		QuarryControllerBlockEntity controller = rig.controller();
		controller.setOwner(null, null);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		controller.claimIfOwnerless(player);
		if (!player.getUUID().equals(controller.getOwner())) {
			helper.fail("the first player to open an ownerless controller must own it, the owner is "
					+ controller.getOwner());
			return;
		}
		rig.hold().release();
		helper.succeed();
	}

	/**
	 * The digger's step, the junk filter and the kept experience survive a save and a load of the controller.
	 *
	 * @implements MOD-952 — progress survives saving the world
	 */
	public static void progressSurvivesASave(GameTestHelper helper) {
		Rig rig = ready(helper);
		QuarryControllerBlockEntity controller = rig.controller();
		controller.digger().restoreStep(2, 3);
		controller.extras.setFilterCell(0, new ItemStack(Items.DIRT));
		controller.extras.addExperience(17);
		var registries = rig.level().registryAccess();
		CompoundTag tag = controller.saveWithoutMetadata(registries);
		controller.digger().restoreStep(0, 0);
		controller.extras.setFilterCell(0, ItemStack.EMPTY);
		controller.extras.giveExperience(helper.makeMockPlayer(GameType.SURVIVAL));
		controller.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
		if (controller.digger().layer() != 2 || controller.digger().index() != 3
				|| !controller.extras.filter().getItem(0).is(Items.DIRT) || controller.extras.experience() != 17) {
			helper.fail("a save must keep the step, the filter and the experience: layer " + controller.digger().layer()
					+ " step " + controller.digger().index() + ", filter " + controller.extras.filter().getItem(0)
					+ ", experience " + controller.extras.experience());
			return;
		}
		rig.hold().release();
		helper.succeed();
	}

	/**
	 * A drill working beside water - a stone under the sea - takes no heat from it: with a heat scale one block fills,
	 * the drill still digs on and its heat stays at nothing (owner's round 2: an overheated drill at the bottom of the
	 * sea made no sense).
	 *
	 * @implements MOD-952 — a drill in water cools itself
	 */
	public static void aDrillInWaterStaysCool(GameTestHelper helper) {
		try (ConfigOverrides o = ConfigOverrides.sync().set("quarryDiggingEnabled", true)
				.set("quarryHeatPerBlock", 1000)) {
			Rig rig = ready(helper);
			BlockPos first = pit(rig, 0);
			BlockPos second = pit(rig, 2);
			rig.set(first, Blocks.STONE.defaultBlockState());
			rig.set(second, Blocks.STONE.defaultBlockState());
			rig.set(first.above(), Blocks.WATER.defaultBlockState());
			rig.set(second.above(), Blocks.WATER.defaultBlockState());
			rig.scanNow();
			QuarryControllerBlockEntity controller = rig.controller();
			if (!digUntilGone(rig, first) || !digUntilGone(rig, second) || controller.heat() != 0) {
				helper.fail("a drill beside water must not heat up and must dig on: status "
						+ controller.workStatus() + ", heat " + controller.heat());
				return;
			}
			rig.hold().release();
			helper.succeed();
		}
	}

	/**
	 * The corner foundations of the main tower's bottom layer - not only the one under the controller - lend the
	 * controller's inventory and water tank to a pipe (owner's round 2: the one socket cell could not be found); the
	 * middle of a side does not, its model is set back two pixels and a pipe there hung in the air (owner, 2026-12-01);
	 * a foundation of another tower lends nothing.
	 *
	 * @implements MOD-952 — the corner foundations of the main tower's foot lend the controller's ports
	 */
	public static void theCornersOfTheMainTowerLendThePorts(GameTestHelper helper) {
		Rig rig = ready(helper);
		rig.scanNow();
		int t = QuarryFrameScan.TOWER;
		BlockPos corner = rig.at(t - 1, QuarryFrameScenarios.BASE, t - 1);
		BlockPos side = rig.at(t / 2, QuarryFrameScenarios.BASE, t - 1);
		BlockPos other = rig.at(QuarryFrameScenarios.FAR + t - 1, QuarryFrameScenarios.BASE, 0);
		var level = rig.level();
		boolean items = dev.alaindustrial.core.item.ItemHostRedirect.lent(level, corner, rig.state(corner),
				Direction.EAST) != null;
		boolean water = dev.alaindustrial.core.fluid.FluidHostRedirect.lent(level, corner, rig.state(corner),
				Direction.EAST) != null;
		boolean sideItems = dev.alaindustrial.core.item.ItemHostRedirect.lent(level, side, rig.state(side),
				Direction.SOUTH) != null;
		boolean otherItems = dev.alaindustrial.core.item.ItemHostRedirect.lent(level, other, rig.state(other),
				Direction.EAST) != null;
		if (!items || !water || sideItems || otherItems) {
			helper.fail("the main tower's far corner must lend items " + items + " and water " + water
					+ ", the middle of its side must lend nothing (lends items " + sideItems
					+ "), another tower's foot must lend nothing (lends items " + otherItems + ")");
			return;
		}
		rig.hold().release();
		helper.succeed();
	}
}
