package dev.alaindustrial.fluid;

import dev.alaindustrial.registry.ModContent;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * Diesel (MOD-251) — the target fraction of the distillation column: 700 mB out of every 1000 mB of
 * crude. Golden-yellow, water-like physics (see {@link DistillateFluid}); its energy value
 * (12 EU/t, one full copper cable) is realised by the liquid fuel generator (MOD-261).
 */
public class DieselFluid extends DistillateFluid {

	public DieselFluid(Fluid.Properties properties) {
		super(properties);
	}

	@Override
	public BlockState createLegacyBlock(FluidState fluidState) {
		return ModContent.DIESEL_BLOCK.get().defaultBlockState()
				.setValue(LiquidBlock.LEVEL, getLegacyLevel(fluidState));
	}
}
