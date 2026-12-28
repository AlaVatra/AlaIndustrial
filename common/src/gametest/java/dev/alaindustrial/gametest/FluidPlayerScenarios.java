package dev.alaindustrial.gametest;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.registry.ModFluidsManifest;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What a player does with the mod's fluids and with water (MOD-1059). Minecraft 26.4 merged the source and the
 * flowing fluid into one {@code Fluid} and gave fluids a fall-distance multiplier, so each rule here is one the
 * port could have changed without an error: the buckets, a fall into oil, a torch met by oil, and the blocks that
 * must react to a water source only.
 */
public final class FluidPlayerScenarios {

	/** This class's world gametests for both loaders (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(FluidPlayerScenarios::everyBucketPoursAndScoops, "fluid_every_bucket_pours_and_scoops"),
				RosterEntry.of(FluidPlayerScenarios::fallIntoOilDoesNotHurt, "fluid_fall_into_oil_does_not_hurt")
						.ticks(60),
				RosterEntry.of(FluidPlayerScenarios::oilWashesATorchOffAsWaterDoes, "fluid_oil_washes_torch_off")
						.ticks(200),
				RosterEntry.of(FluidPlayerScenarios::chestTakesWaterOnlyFromASource,
						"fluid_chest_dry_in_flowing_water"),
				RosterEntry.of(FluidPlayerScenarios::soilIsWashedByAWaterSourceOnly,
						"fluid_soil_washed_by_source_only"));

		private Roster() {}
	}

	private FluidPlayerScenarios() {}

	/** The mod's fluids that have a bucket; a literal, so a bucket that stops resolving fails instead of skipping. */
	private static final int BUCKETS = 6;

	private static final BlockPos CELL = new BlockPos(2, 2, 2);

	/**
	 * Each fluid's bucket, right-clicked the way a player does it (ray trace and hand swap included): it leaves a
	 * source in the world and an empty bucket in the hand, and the empty bucket takes the source back.
	 *
	 * @implements MOD-1059-FLU01 — every bucket of the mod places a source and empties, and scoops it back
	 */
	public static void everyBucketPoursAndScoops(GameTestHelper helper) {
		pit(helper, CELL, 1);
		BlockPos at = helper.absolutePos(CELL);
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		Vec3 stand = helper.absoluteVec(new Vec3(2.5, 4.0, 2.5));
		player.snapTo(stand.x, stand.y, stand.z, 0.0F, 90.0F);
		int tried = 0;
		for (ModFluidsManifest.FluidDef<?> def : ModFluidsManifest.FLUIDS) {
			Item bucket = BuiltInRegistries.ITEM.getValue(Industrialization.id(def.id() + "_bucket"));
			if (bucket == Items.AIR) {
				continue;
			}
			tried++;
			Fluid fluid = BuiltInRegistries.FLUID.getValue(Industrialization.id(def.id()));
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(bucket));
			click(helper, player);
			helper.assertTrue(helper.getLevel().getFluidState(at).isSourceOfType(fluid),
					def.id() + ": the bucket left no source, the cell holds " + helper.getLevel().getFluidState(at));
			helper.assertTrue(player.getMainHandItem().is(Items.BUCKET),
					def.id() + ": the poured bucket is not empty but " + player.getMainHandItem());
			click(helper, player);
			helper.assertTrue(helper.getLevel().getFluidState(at).isEmpty(),
					def.id() + ": the empty bucket did not take the source");
			helper.assertTrue(player.getMainHandItem().is(bucket),
					def.id() + ": scooping gave " + player.getMainHandItem());
		}
		helper.assertTrue(tried == BUCKETS, "expected " + BUCKETS + " buckets, found " + tried);
		helper.succeed();
	}

	private static void click(GameTestHelper helper, ServerPlayer player) {
		player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
	}

	/**
	 * Two pigs come down with the same long fall behind them, one into oil two blocks deep, one onto stone.
	 *
	 * @implements MOD-1059-FLU02 — a long fall ends without damage in deep oil and hurts on stone
	 */
	public static void fallIntoOilDoesNotHurt(GameTestHelper helper) {
		BlockPos stoneCell = new BlockPos(5, 2, 2);
		pit(helper, CELL, 2);
		pit(helper, stoneCell, 2);
		helper.setBlock(CELL, ModContent.OIL_BLOCK.get());
		helper.setBlock(CELL.above(), ModContent.OIL_BLOCK.get());
		Pig inOil = fallingPig(helper, CELL.above(2));
		Pig onStone = fallingPig(helper, stoneCell.above(2));
		helper.runAfterDelay(40, () -> {
			helper.assertTrue(onStone.getHealth() < onStone.getMaxHealth(),
					"rig is wrong: the same fall onto stone did not hurt");
			helper.assertTrue(inOil.isAlive() && inOil.getHealth() == inOil.getMaxHealth(),
					"the fall into oil hurt: " + inOil.getHealth() + " of " + inOil.getMaxHealth());
			helper.succeed();
		});
	}

	private static Pig fallingPig(GameTestHelper helper, BlockPos cell) {
		Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, cell);
		pig.fallDistance = 8.0;
		return pig;
	}

	/**
	 * A vanilla torch one cell away from a source, in oil and in water side by side: both fluids flow into its cell
	 * and take it away.
	 *
	 * @implements MOD-1059-FLU03 — flowing oil washes a torch off as water does
	 */
	public static void oilWashesATorchOffAsWaterDoes(GameTestHelper helper) {
		trench(helper, 2, Blocks.WATER);
		trench(helper, 5, ModContent.OIL_BLOCK.get());
		helper.assertBlockPresent(Blocks.TORCH, new BlockPos(3, 2, 2));
		helper.assertBlockPresent(Blocks.TORCH, new BlockPos(3, 2, 5));
		helper.runAfterDelay(150, () -> {
			helper.assertBlockPresent(Blocks.WATER, new BlockPos(3, 2, 2));
			helper.assertBlockPresent(ModContent.OIL_BLOCK.get(), new BlockPos(3, 2, 5));
			helper.succeed();
		});
	}

	/** A closed two-cell trench along x at row {@code z}: a source of {@code liquid}, then a standing torch. */
	private static void trench(GameTestHelper helper, int z, Block liquid) {
		for (int x = 1; x <= 4; x++) {
			for (int dz = -1; dz <= 1; dz++) {
				helper.setBlock(new BlockPos(x, 1, z + dz), Blocks.STONE);
				if (dz != 0 || x == 1 || x == 4) {
					helper.setBlock(new BlockPos(x, 2, z + dz), Blocks.STONE);
				}
			}
		}
		helper.setBlock(new BlockPos(3, 2, z), Blocks.TORCH);
		helper.setBlock(new BlockPos(2, 2, z), liquid);
	}

	/**
	 * An iron chest placed by hand into flowing water stays dry; the same click into a water source floods it.
	 *
	 * @implements MOD-1059-FLU04 — a mod chest is waterlogged by a water source, never by flowing water
	 */
	public static void chestTakesWaterOnlyFromASource(GameTestHelper helper) {
		boolean inFlowing = chestWaterlogged(helper, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3));
		boolean inSource = chestWaterlogged(helper, Blocks.WATER.defaultBlockState());
		helper.assertTrue(!inFlowing, "a chest placed into flowing water holds water");
		helper.assertTrue(inSource, "a chest placed into a water source must be waterlogged");
		helper.succeed();
	}

	private static boolean chestWaterlogged(GameTestHelper helper, BlockState water) {
		pit(helper, CELL, 1);
		helper.setBlock(CELL, water);
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		ItemStack chest = new ItemStack(ModContent.IRON_CHEST.get());
		player.setItemInHand(InteractionHand.MAIN_HAND, chest);
		BlockPos floor = helper.absolutePos(CELL.below());
		player.gameMode.useItemOn(player, helper.getLevel(), chest, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(floor).add(0.0, 0.5, 0.0), Direction.UP, floor, false));
		BlockState placed = helper.getBlockState(CELL);
		helper.assertTrue(placed.is(ModContent.IRON_CHEST.get()), "the chest was not placed: " + placed);
		return placed.getValue(BlockStateProperties.WATERLOGGED);
	}

	/**
	 * Contaminated soil decays twice as fast under water. With the dry chance at 50 and a random whose first roll
	 * lies between 50 and 99, one random tick decays the soil under a source and leaves it under flowing water.
	 *
	 * @implements MOD-1059-FLU05 — irradiated soil counts a water source above it, not flowing water
	 */
	public static void soilIsWashedByAWaterSourceOnly(GameTestHelper helper) {
		List<String> wrong = new ArrayList<>();
		try (ConfigOverrides config = ConfigOverrides.sync()) {
			config.set("reactorFalloutDecayChancePercent", 50);
			if (decays(helper, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3))) {
				wrong.add("flowing water washed the soil");
			}
			if (!decays(helper, Blocks.WATER.defaultBlockState())) {
				wrong.add("a water source did not wash the soil");
			}
		}
		helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
		helper.succeed();
	}

	private static boolean decays(GameTestHelper helper, BlockState water) {
		pit(helper, CELL, 1);
		BlockPos soil = CELL.below();
		helper.setBlock(soil, ModContent.IRRADIATED_SOIL.get());
		helper.setBlock(CELL, water);
		BlockState before = helper.getBlockState(soil);
		long seed = 0L;
		while (RandomSource.create(seed).nextInt(100) < 50) {
			seed++;
		}
		before.randomTick(helper.getLevel(), helper.absolutePos(soil), RandomSource.create(seed));
		return helper.getBlockState(soil) != before;
	}

	/** An empty one-cell pit {@code depth} deep: stone floor under {@code cell} and stone walls around it. */
	private static void pit(GameTestHelper helper, BlockPos cell, int depth) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				helper.setBlock(cell.offset(dx, -1, dz), Blocks.STONE);
				for (int dy = 0; dy < depth; dy++) {
					helper.setBlock(cell.offset(dx, dy, dz), dx == 0 && dz == 0 ? Blocks.AIR : Blocks.STONE);
				}
			}
		}
	}
}
