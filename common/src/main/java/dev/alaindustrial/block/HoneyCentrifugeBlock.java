package dev.alaindustrial.block;

import dev.alaindustrial.block.entity.HoneyCentrifugeBlockEntity;
import dev.alaindustrial.client.ServerBalance;
import dev.alaindustrial.core.tooltip.HasMachineTooltip;
import dev.alaindustrial.core.tooltip.MachineTooltipSpec;
import dev.alaindustrial.registry.ModSounds;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Honey Centrifuge block (MOD-924) — a full cube that faces the player and shows its "on" model, a
 * spinning drum on the front face, while an operation runs. Its soft drum hum loops while it is lit
 * (pattern A, MOD-1044), so it ticks with the hum ticker.
 */
public class HoneyCentrifugeBlock extends LitMachineBlock implements MachineHumProvider, HasMachineTooltip {
	public HoneyCentrifugeBlock(Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new HoneyCentrifugeBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
			BlockEntityType<T> type) {
		return humMachineTicker(level);
	}

	@Override
	public Supplier<SoundEvent> humSound() {
		return ModSounds.HONEY_CENTRIFUGE_HUM;
	}

	@Override
	public float humVolume() {
		// A little louder than the 0.35 default: at 0.25 the soft drum hum was lost in-game (owner's check,
		// 2026-12-06). The .ogg is normalised to macerator_grind's loudness, so the block alone sets the difference.
		return 0.45f;
	}

	/** Hover tooltip of this block's item (MOD-716, ADR-040). */
	@Override
	public MachineTooltipSpec machineTooltip() {
		return MachineTooltipSpec.processing(ServerBalance::machineEuPerTickEffective,
				() -> ServerBalance.scaledDuration(ServerBalance.honeyCentrifugeDuration()),
				ServerBalance::machineBuffer);
	}
}
