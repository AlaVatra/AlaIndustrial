package dev.alaindustrial.block;

import dev.alaindustrial.block.entity.CreativeEnergySinkBlockEntity;
import dev.alaindustrial.core.tooltip.HasMachineTooltip;
import dev.alaindustrial.core.tooltip.MachineTooltipSpec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The Creative Energy Sink (MOD-1016), the pair of {@link CreativeEnergySourceBlock}: a consumer with no bottom.
 * All behaviour lives in {@link CreativeEnergySinkBlockEntity}.
 *
 * <p>No {@code FACING}: every face takes energy. {@code LIT} says energy came in during the last seconds, so a
 * test stand shows at a glance which lines deliver.
 */
public class CreativeEnergySinkBlock extends AbstractMachineBlock implements HasMachineTooltip {

	public CreativeEnergySinkBlock(Properties properties) {
		super(properties);
		registerDefaultState(getStateDefinition().any().setValue(BlockStateProperties.LIT, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(BlockStateProperties.LIT);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new CreativeEnergySinkBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
			BlockEntityType<T> type) {
		return machineTicker(level);
	}

	/** Only the right-click: the intake is whatever the window says, so there is no figure to promise here. */
	@Override
	public MachineTooltipSpec machineTooltip() {
		return new MachineTooltipSpec(null, List.of(), List.of(
				MachineTooltipSpec.action(MachineTooltipSpec.KEY_OPEN_MACHINE)));
	}
}
