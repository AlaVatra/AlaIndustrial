package dev.alaindustrial.gametest;

import dev.alaindustrial.fluid.FluidImmersion;
import dev.alaindustrial.registry.ModContent;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Air supply of a living mob whose head is in one of the mod's fluids (MOD-1059), on both loaders.
 *
 * <p>Only crude oil drowns ({@link FluidImmersion#drowns()}); the distillates and honey are harmless, so a head in
 * them gets its air back as in open air. Vanilla's {@code LivingEntity#baseTick} refills air everywhere but water,
 * while NeoForge's breathe hook stops the refill in any fluid the entity cannot drown in; the mod restores it
 * there ({@code NeoForgeFluidBreathing}). A real pig is used, not the mock player, whose {@code baseTick} never runs.
 */
public final class FluidBreathingScenarios {

	/** This class's world gametests for both loaders (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(FluidBreathingScenarios::airComesBackInDiesel,
						"fluid_breathing_air_comes_back_in_diesel").ticks(60),
				RosterEntry.of(FluidBreathingScenarios::airComesBackInHoney,
						"fluid_breathing_air_comes_back_in_honey").ticks(60),
				RosterEntry.of(FluidBreathingScenarios::airRunsOutInCrudeOil,
						"fluid_breathing_air_runs_out_in_crude_oil").ticks(60));

		private Roster() {}
	}

	private FluidBreathingScenarios() {}

	/** The air the pig starts with: well below the maximum, so both directions show. */
	private static final int START_AIR = 100;

	/** How long the pig breathes before the air is read: enough for several refill or drain steps. */
	private static final int WAIT_TICKS = 10;

	/** The bottom cell of the fluid column; the column is this cell and the one above it. */
	private static final BlockPos COLUMN = new BlockPos(2, 2, 2);

	/**
	 * @implements MOD-1059-BRE01 — a pig with its head in diesel gets its air back (more than it started with, not
	 *     more than its maximum)
	 */
	public static void airComesBackInDiesel(GameTestHelper helper) {
		assertAirComesBack(helper, "diesel", () -> ModContent.DIESEL_BLOCK.get());
	}

	/** @implements MOD-1059-BRE03 — a pig with its head in honey gets its air back, as in diesel */
	public static void airComesBackInHoney(GameTestHelper helper) {
		assertAirComesBack(helper, "honey", () -> ModContent.HONEY_BLOCK.get());
	}

	private static void assertAirComesBack(GameTestHelper helper, String fluid, Supplier<Block> liquid) {
		Pig pig = submergedPig(helper, liquid);
		helper.runAfterDelay(WAIT_TICKS, () -> {
			int air = pig.getAirSupply();
			helper.assertTrue(air > START_AIR && air <= pig.getMaxAirSupply(),
					"a pig with its head in " + fluid + " must regain air: started at " + START_AIR + ", now " + air
							+ " (max " + pig.getMaxAirSupply() + ")");
			helper.succeed();
		});
	}

	/** @implements MOD-1059-BRE02 — a pig with its head in crude oil loses air */
	public static void airRunsOutInCrudeOil(GameTestHelper helper) {
		Pig pig = submergedPig(helper, () -> ModContent.OIL_BLOCK.get());
		helper.runAfterDelay(WAIT_TICKS, () -> {
			int air = pig.getAirSupply();
			helper.assertTrue(air < START_AIR,
					"a pig with its head in crude oil must lose air: started at " + START_AIR + ", now " + air);
			helper.succeed();
		});
	}

	/**
	 * A closed two-cell column of {@code liquid} source blocks (stone floor, walls and lid, so nothing flows and the
	 * pig cannot float out), a pig without free will standing in it with {@link #START_AIR} air; fails the test if
	 * the pig's eyes are not in the fluid, since then the reading would prove nothing.
	 */
	private static Pig submergedPig(GameTestHelper helper, Supplier<Block> liquid) {
		helper.setBlock(COLUMN.below(), Blocks.STONE);
		helper.setBlock(COLUMN.above(2), Blocks.STONE);
		for (int dy = 0; dy < 2; dy++) {
			BlockPos cell = COLUMN.above(dy);
			for (Direction side : Direction.Plane.HORIZONTAL) {
				helper.setBlock(cell.relative(side), Blocks.STONE);
			}
			helper.setBlock(cell, liquid.get().defaultBlockState());
		}
		Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, COLUMN);
		pig.setAirSupply(START_AIR);
		if (FluidImmersion.atEyes(pig) == null) {
			helper.fail("fixture error: the pig's eyes are not in " + liquid.get() + " at " + pig.position());
		}
		return pig;
	}
}
