package dev.alaindustrial.gametest;

import static dev.alaindustrial.gametest.AlaGameTestHelper.drive;
import static dev.alaindustrial.gametest.MachineRig.AMPLE_EU;
import static dev.alaindustrial.gametest.MachineRig.DRIVE_TICKS;
import static dev.alaindustrial.gametest.MachineRig.processing;

import dev.alaindustrial.block.entity.AbstractProcessingMachineBlockEntity;
import dev.alaindustrial.block.entity.ProcessingMachineStatus;
import dev.alaindustrial.recipe.AlaProcessingRecipe;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.registry.ModRecipes;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Metal former (MOD-382): four ingots become one gear with no wooden core, a partial portion names itself,
 * and every gear the machine is meant to make has its forming recipe.
 */
public final class MetalFormerScenarios {

	/** This class's world gametests for every loader (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(MetalFormerScenarios::tcMetalforme001Fun01_fourIngotsMakeOneGear,
						"metal_former_four_ingots_make_a_gear").ticks(20, 40),
				RosterEntry.of(MetalFormerScenarios::tcMetalforme001Fun02_partialPortionWaits,
						"metal_former_partial_portion_waits").ticks(20, 40),
				RosterEntry.of(MetalFormerScenarios::tcMetalforme001Fun03_everyGearHasAFormingRecipe,
						"metal_former_every_gear_recipe").ticks(20, 40));

		private Roster() {}
	}

	private MetalFormerScenarios() {
	}

	/** One gear and the material four of which press it. */
	private record GearCase(Item input, Item gear) {
	}

	/**
	 * Five iron ingots in, power on: one operation takes four of them and leaves one iron gear; the fifth
	 * ingot stays, because a gear is a four-ingot portion.
	 *
	 * @implements TC-METALFORME-001-FUN01 — 4 iron ingots make 1 iron gear and nothing else is consumed.
	 */
	public static void tcMetalforme001Fun01_fourIngotsMakeOneGear(GameTestHelper helper) {
		AbstractProcessingMachineBlockEntity be = processing(helper, ModContent.METAL_FORMER.get());
		be.getEnergyStorage().setAmountUntracked(AMPLE_EU);
		be.setItem(0, new ItemStack(Items.IRON_INGOT, 5));

		drive(be, helper, DRIVE_TICKS);

		ItemStack out = be.getItem(1);
		if (!out.is(ModContent.IRON_GEAR.get()) || out.getCount() != 1) {
			helper.fail("5 iron ingots must give exactly 1 iron gear in one portion, output slot holds " + out);
			return;
		}
		ItemStack left = be.getItem(0);
		if (!left.is(Items.IRON_INGOT) || left.getCount() != 1) {
			helper.fail("one portion takes 4 ingots, so 1 must remain, input slot holds " + left);
			return;
		}
		helper.succeed();
	}

	/**
	 * Three ingots of the four a gear needs: the press waits and says why instead of looking jammed.
	 *
	 * @implements TC-METALFORME-001-FUN02 — 3 ingots report NOT_ENOUGH_INPUT, the fourth makes it READY.
	 * @covers R-GUI-03
	 */
	public static void tcMetalforme001Fun02_partialPortionWaits(GameTestHelper helper) {
		AbstractProcessingMachineBlockEntity be = processing(helper, ModContent.METAL_FORMER.get());
		be.getEnergyStorage().setAmountUntracked(AMPLE_EU);
		be.setItem(0, new ItemStack(Items.GOLD_INGOT, 3));
		drive(be, helper, 1);
		if (be.status() != ProcessingMachineStatus.NOT_ENOUGH_INPUT) {
			helper.fail("3 of a 4-ingot portion must report NOT_ENOUGH_INPUT, reports " + be.status());
			return;
		}
		be.setItem(0, new ItemStack(Items.GOLD_INGOT, 4));
		drive(be, helper, 1);
		if (be.status() != ProcessingMachineStatus.READY) {
			helper.fail("a full 4-ingot portion must report READY, reports " + be.status());
			return;
		}
		helper.succeed();
	}

	/**
	 * The five gears the task names (iron, gold, silver, electrum, stone) each come from four of their material,
	 * looked up through the forming family itself, as the machine does.
	 *
	 * @implements TC-METALFORME-001-FUN03 — every gear has a forming recipe of 4 inputs to 1 gear.
	 */
	public static void tcMetalforme001Fun03_everyGearHasAFormingRecipe(GameTestHelper helper) {
		List<GearCase> cases = List.of(
				new GearCase(Items.IRON_INGOT, ModContent.IRON_GEAR.get()),
				new GearCase(Items.GOLD_INGOT, ModContent.GOLD_GEAR.get()),
				new GearCase(ModContent.SILVER_INGOT.get(), ModContent.SILVER_GEAR.get()),
				new GearCase(ModContent.ELECTRUM_INGOT.get(), ModContent.ELECTRUM_GEAR.get()),
				new GearCase(Items.COBBLESTONE, ModContent.STONE_GEAR.get()));
		for (GearCase c : cases) {
			AlaProcessingRecipe recipe = ModRecipes.lookup(ModRecipes.FORMING.newCheck(), helper.getLevel(),
					new ItemStack(c.input(), 4));
			if (recipe == null || !recipe.resultStack().is(c.gear()) || recipe.resultStack().getCount() != 1) {
				helper.fail("4 " + c.input() + " in the metal former must make 1 " + c.gear() + ", got " + recipe);
				return;
			}
		}
		helper.succeed();
	}
}
