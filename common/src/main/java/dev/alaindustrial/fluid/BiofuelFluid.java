package dev.alaindustrial.fluid;

import dev.alaindustrial.registry.ModContent;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * Biofuel (MOD-146) — what the fermenter brews out of organic waste and water. Olive-green and
 * thin, it is the mod's first fuel that is farmed rather than pumped.
 *
 * <p><b>Nothing burns it yet.</b> Its only consumer today is the distillation column, which cracks
 * it into nutrient solution for the sprinkler. It carries {@code c:combustion_fuels} so a fuel-
 * burning machine — this mod's planned semifluid generator, or another mod's — picks it up the day
 * one exists, but no class in this mod reads that tag at present. Saying otherwise here would be a
 * promise the game does not keep.
 *
 * <p>Physics come from {@link DistillateFluid} unchanged — it is a refined liquid poured between
 * tanks, so it behaves like the two oil fractions rather than like crude.
 */
public class BiofuelFluid extends DistillateFluid {

	public BiofuelFluid(Fluid.Properties properties) {
		super(properties);
	}

	@Override
	public BlockState createLegacyBlock(FluidState fluidState) {
		return ModContent.BIOFUEL_BLOCK.get().defaultBlockState()
				.setValue(LiquidBlock.LEVEL, getLegacyLevel(fluidState));
	}
}
