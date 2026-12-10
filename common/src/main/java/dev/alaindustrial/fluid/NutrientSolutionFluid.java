package dev.alaindustrial.fluid;

import dev.alaindustrial.registry.ModContent;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * Nutrient solution (MOD-525) — biofuel run through the distillation column a second time, ending
 * the organic chain the fermenter starts. Bright green and the thinnest liquid the mod makes; the
 * sprinkler sprays it over farmland and into a crystal greenhouse.
 *
 * <p>It is the one mod fluid that is not a fuel: nothing burns it, and its only consumer is the
 * sprinkler. Physics still come from {@link DistillateFluid} — a machine product poured between
 * tanks, harmless to stand in.
 */
public class NutrientSolutionFluid extends DistillateFluid {

	public NutrientSolutionFluid(Fluid.Properties properties) {
		super(properties);
	}

	@Override
	public BlockState createLegacyBlock(FluidState fluidState) {
		return ModContent.NUTRIENT_SOLUTION_BLOCK.get().defaultBlockState()
				.setValue(LiquidBlock.LEVEL, getLegacyLevel(fluidState));
	}
}
