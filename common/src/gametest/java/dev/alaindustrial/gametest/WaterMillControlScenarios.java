package dev.alaindustrial.gametest;

import dev.alaindustrial.block.HorizontalMachineBlock;
import dev.alaindustrial.block.entity.WaterMillBlockEntity;
import dev.alaindustrial.core.environment.PartRuntime;
import dev.alaindustrial.core.environment.WaterMillCells;
import dev.alaindustrial.core.environment.WaterMillCells.Cell;
import dev.alaindustrial.core.environment.WaterMillCells.Water;
import dev.alaindustrial.core.environment.WaterMillDrive;
import dev.alaindustrial.item.misc.DurableComponentItem;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.registry.ModDataComponents;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The water mill's brake, window cells, wheel span and wheel wood (MOD-1008, MOD-1003, MOD-1010, MOD-1012). */
public final class WaterMillControlScenarios {

	/** This class's world gametests for every loader (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(WaterMillControlScenarios::waterMill_redstoneBrakesTheWheel,
								"water_mill_redstone_brakes_the_wheel")
						.fabricId("WaterMillControlGameTest", "waterMill_redstoneBrakesTheWheel").ticks(20, 40),
				RosterEntry.of(WaterMillControlScenarios::waterMill_windowCellsFollowTheWater,
								"water_mill_window_cells_follow_the_water")
						.fabricId("WaterMillControlGameTest", "waterMill_windowCellsFollowTheWater").ticks(20, 40),
				RosterEntry.of(WaterMillControlScenarios::waterMill_statsTellHowLongTheWheelLasts,
								"water_mill_stats_tell_how_long_the_wheel_lasts")
						.fabricId("WaterMillControlGameTest", "waterMill_statsTellHowLongTheWheelLasts")
						.ticks(20, 40),
				RosterEntry.of(WaterMillControlScenarios::waterMillWheel_planksChangeOnlyTheWood,
								"water_mill_wheel_planks_change_only_the_wood")
						.fabricId("WaterMillControlGameTest", "waterMillWheel_planksChangeOnlyTheWood")
						.ticks(20, 40));

		private Roster() {}
	}

	private static final BlockPos POS = new BlockPos(2, 2, 2);

	private WaterMillControlScenarios() {}

	private static BlockState flowing() {
		return Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1);
	}

	private static WaterMillBlockEntity mill(GameTestHelper helper, Direction facing) {
		helper.setBlock(POS, ModContent.WATER_MILL.get().defaultBlockState()
				.setValue(HorizontalMachineBlock.FACING, facing));
		return helper.getBlockEntity(POS, WaterMillBlockEntity.class);
	}

	/**
	 * A signal stops the output and the wear and keeps the buffer; without it the mill works as before. Red before
	 * MOD-1008: the mill went on generating beside a redstone block.
	 *
	 * @implements MOD-1008
	 */
	public static void waterMill_redstoneBrakesTheWheel(GameTestHelper helper) {
		try (ConfigOverrides o = ConfigOverrides.sync().set("waterMillWheelEuPerDamage", 1)) {
			WaterMillBlockEntity mill = mill(helper, Direction.NORTH);
			helper.setBlock(WaterMillDrive.cell(POS, Direction.NORTH, Cell.BOTTOM), flowing());
			mill.setItem(WaterMillBlockEntity.WHEEL_SLOT, new ItemStack(ModContent.WATER_MILL_WHEEL.get()));
			AlaGameTestHelper.drive(mill, helper, 4);
			long made = mill.getEnergyStorage().getAmount();
			int worn = mill.getItem(WaterMillBlockEntity.WHEEL_SLOT).getDamageValue();
			if (made <= 0 || worn <= 0) {
				helper.fail("the mill must run before it is braked; made " + made + ", worn " + worn);
			}
			helper.setBlock(POS.above(), Blocks.REDSTONE_BLOCK);
			AlaGameTestHelper.drive(mill, helper, 10);
			if (mill.getDataAccess().get(3) != WaterMillBlockEntity.MODE_BRAKED || mill.getDataAccess().get(2) != 0) {
				helper.fail("a powered mill must report the brake and a standing wheel; mode "
						+ mill.getDataAccess().get(3) + ", sides " + mill.getDataAccess().get(2));
			}
			if (mill.getEnergyStorage().getAmount() != made
					|| mill.getItem(WaterMillBlockEntity.WHEEL_SLOT).getDamageValue() != worn) {
				helper.fail("a braked mill must neither make EU nor wear its wheel, nor lose what it holds");
			}
			helper.setBlock(POS.above(), Blocks.AIR);
			AlaGameTestHelper.drive(mill, helper, 4);
			if (mill.getEnergyStorage().getAmount() <= made
					|| mill.getItem(WaterMillBlockEntity.WHEEL_SLOT).getDamageValue() <= worn) {
				helper.fail("the mill must run again once the signal is gone");
			}
			helper.succeed();
		}
	}

	/**
	 * The window's cells name the right cell for every facing, tell a current from standing water, and say nothing
	 * without a wheel.
	 *
	 * @implements MOD-1003
	 */
	public static void waterMill_windowCellsFollowTheWater(GameTestHelper helper) {
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			WaterMillBlockEntity mill = mill(helper, facing);
			helper.setBlock(WaterMillDrive.cell(POS, facing, Cell.LEFT), flowing());
			helper.setBlock(WaterMillDrive.cell(POS, facing, Cell.TOP), Blocks.WATER.defaultBlockState());
			int channel = WaterMillBlockEntity.Channel.CELLS.ordinal();
			if (mill.getDataAccess().get(channel) != 0) {
				helper.fail("a mill without a wheel must show no cells, facing " + facing);
			}
			mill.setItem(WaterMillBlockEntity.WHEEL_SLOT, new ItemStack(ModContent.WATER_MILL_WHEEL.get()));
			int mask = mill.getDataAccess().get(channel);
			// The left of a player who faces the wheel is the facing turned clockwise.
			BlockPos left = POS.relative(facing).relative(facing.getClockWise());
			if (!WaterMillDrive.cell(POS, facing, Cell.LEFT).equals(left)
					|| WaterMillCells.at(mask, Cell.LEFT) != Water.FLOWING
					|| WaterMillCells.at(mask, Cell.TOP) != Water.STILL
					|| WaterMillCells.at(mask, Cell.RIGHT) != Water.NONE
					|| WaterMillCells.at(mask, Cell.BOTTOM) != Water.NONE) {
				helper.fail("the window's cells do not match the water, facing " + facing + ", mask " + mask);
			}
			helper.setBlock(POS, Blocks.AIR);
			for (Cell cell : Cell.values()) {
				helper.setBlock(WaterMillDrive.cell(POS, facing, cell), Blocks.AIR);
			}
		}
		helper.succeed();
	}

	/**
	 * The statistics say how long the wheel lasts at the present rate and how worn it is; a braked mill has no span;
	 * without the chip nothing is worked out.
	 *
	 * @implements MOD-1010
	 */
	public static void waterMill_statsTellHowLongTheWheelLasts(GameTestHelper helper) {
		WaterMillBlockEntity mill = mill(helper, Direction.NORTH);
		helper.setBlock(WaterMillDrive.cell(POS, Direction.NORTH, Cell.BOTTOM), flowing());
		ItemStack wheel = new ItemStack(ModContent.WATER_MILL_WHEEL.get());
		wheel.setDamageValue(wheel.getMaxDamage() / 2);
		mill.setItem(WaterMillBlockEntity.WHEEL_SLOT, wheel);
		AlaGameTestHelper.drive(mill, helper, 2);
		if (mill.partReadout() != null) {
			helper.fail("a mill without the statistics chip must not work the span out");
		}
		mill.setItem(mill.upgradeSlotStart() + 2, new ItemStack(ModContent.STATS_CHIP.get()));
		AlaGameTestHelper.drive(mill, helper, 2);
		PartRuntime.Readout readout = mill.partReadout();
		if (readout == null || readout.wornPercent() != 50 || readout.ticksLeft() <= 0) {
			helper.fail("a running mill must tell its wheel's span and wear; got " + readout);
		}
		helper.setBlock(POS.above(), Blocks.REDSTONE_BLOCK);
		AlaGameTestHelper.drive(mill, helper, 2);
		readout = mill.partReadout();
		if (readout == null || readout.ticksLeft() != PartRuntime.STOPPED) {
			helper.fail("a braked mill has no span to show; got " + readout);
		}
		helper.succeed();
	}

	/**
	 * A wheel crafted with planks takes their wood and keeps its wear and its repairs; every wood of the game has its
	 * recipe, and the mill runs on any of them.
	 *
	 * @implements MOD-1012
	 */
	public static void waterMillWheel_planksChangeOnlyTheWood(GameTestHelper helper) {
		for (Holder<Item> planks : BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.PLANKS)) {
			Identifier id = BuiltInRegistries.ITEM.getKey(planks.value());
			if (!id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) {
				continue;
			}
			ItemStack worn = new ItemStack(ModContent.WATER_MILL_WHEEL.get());
			worn.setDamageValue(123);
			DurableComponentItem.setRepairs(worn, 2);
			CraftingInput input = CraftingInput.of(2, 1, List.of(worn, new ItemStack(planks.value())));
			ItemStack out = helper.getLevel().getServer().getRecipeManager()
					.getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
					.map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
			if (!out.is(ModContent.WATER_MILL_WHEEL.get()) || !id.equals(out.get(ModDataComponents.WHEEL_WOOD.get()))
					|| out.getDamageValue() != 123 || DurableComponentItem.repairs(out) != 2) {
				helper.fail("a wheel with " + id + " must change its wood and nothing else; got " + out);
			}
		}
		WaterMillBlockEntity mill = mill(helper, Direction.NORTH);
		helper.setBlock(WaterMillDrive.cell(POS, Direction.NORTH, Cell.BOTTOM), flowing());
		ItemStack spruce = new ItemStack(ModContent.WATER_MILL_WHEEL.get());
		spruce.set(ModDataComponents.WHEEL_WOOD.get(), BuiltInRegistries.ITEM.getKey(Items.SPRUCE_PLANKS));
		if (!mill.canPlaceItem(WaterMillBlockEntity.WHEEL_SLOT, spruce)) {
			helper.fail("the slot must take a wheel of any wood");
		}
		mill.setItem(WaterMillBlockEntity.WHEEL_SLOT, spruce);
		AlaGameTestHelper.drive(mill, helper, 3);
		if (mill.getEnergyStorage().getAmount() <= 0) {
			helper.fail("a wheel of another wood must run the mill as an oak one does");
		}
		helper.succeed();
	}
}
