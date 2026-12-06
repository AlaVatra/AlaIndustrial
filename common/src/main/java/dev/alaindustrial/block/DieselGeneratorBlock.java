package dev.alaindustrial.block;

import dev.alaindustrial.block.entity.DieselGeneratorBlockEntity;
import dev.alaindustrial.client.ServerBalance;
import dev.alaindustrial.core.tooltip.HasMachineTooltip;
import dev.alaindustrial.core.tooltip.MachineTooltipSpec;
import dev.alaindustrial.registry.ModSounds;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Diesel generator (MOD-261): faces the player, lights up while burning liquid fuel and puffs exhaust from its
 * stack. The model is a placeholder cube for now; the exhaust point is one constant so the final model only moves
 * that.
 */
public class DieselGeneratorBlock extends LitMachineBlock implements MachineHumProvider, HasMachineTooltip {
	/** Height of the exhaust above the block's floor, in block units: just over the top face of the cube. */
	public static final double EXHAUST_Y = 1.05D;

	public DieselGeneratorBlock(Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new DieselGeneratorBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
			BlockEntityType<T> type) {
		return humMachineTicker(level);
	}

	@Override
	public Supplier<SoundEvent> humSound() {
		return ModSounds.DIESEL_GENERATOR_HUM;
	}

	@Override
	public float humVolume() {
		// A little quieter than the 0.4 of the solid-fuel generator (owner's call, 2026-12-06, MOD-1044). The .ogg
		// itself is normalised to generator_hum's loudness, so the block alone sets the difference.
		return 0.3f;
	}

	/**
	 * Exhaust over a running generator: vanilla smoke, client-side, no particle of our own. A puff every other tick
	 * or so, rising from the centre of the top face (the block is a full cube, so the facing does not move it).
	 */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!state.getValue(LIT) || random.nextInt(2) != 0) {
			return;
		}
		level.addParticle(ParticleTypes.SMOKE,
				pos.getX() + 0.5D + (random.nextDouble() - 0.5D) * 0.1D,
				pos.getY() + EXHAUST_Y,
				pos.getZ() + 0.5D + (random.nextDouble() - 0.5D) * 0.1D,
				0.0D, 0.05D + random.nextDouble() * 0.03D, 0.0D);
	}

	/** Hover tooltip of this block's item (MOD-716, ADR-040): diesel output up front, the other fuels under Shift. */
	@Override
	public MachineTooltipSpec machineTooltip() {
		return new MachineTooltipSpec(MachineTooltipSpec.Tier.LV,
				List.of(MachineTooltipSpec.stat("energy_output_diesel", ServerBalance::dieselEuPerTick),
						MachineTooltipSpec.stat("capacity", ServerBalance::dieselGeneratorBuffer)),
				List.of(MachineTooltipSpec.stat("energy_output_fuel_oil", ServerBalance::fuelOilEuPerTick),
						MachineTooltipSpec.stat("energy_output_biofuel", ServerBalance::biofuelEuPerTick),
						MachineTooltipSpec.stat("diesel_burn_ticks", ServerBalance::dieselGeneratorBurnTicks)));
	}
}
