package dev.alaindustrial.fluid;

import dev.alaindustrial.registry.ModContent;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * Fuel oil (MOD-251) — the heavy residue of distillation: 200 mB out of every 1000 mB of crude.
 * Thick dark-brown, water-like physics (see {@link DistillateFluid}); burns at half diesel's rate
 * (6 EU/t) in the liquid fuel generator (MOD-261) — more hassle per bucket, less return, exactly
 * what a bottom fraction should feel like.
 */
public class FuelOilFluid extends DistillateFluid {

	public FuelOilFluid(Fluid.Properties properties) {
		super(properties);
	}

	@Override
	public BlockState createLegacyBlock(FluidState fluidState) {
		return ModContent.FUEL_OIL_BLOCK.get().defaultBlockState()
				.setValue(LiquidBlock.LEVEL, getLegacyLevel(fluidState));
	}
}
