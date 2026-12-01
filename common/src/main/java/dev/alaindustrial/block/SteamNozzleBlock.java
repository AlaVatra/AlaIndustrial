package dev.alaindustrial.block;

import com.mojang.serialization.MapCodec;
import dev.alaindustrial.block.entity.SteamNozzleBlockEntity;
import dev.alaindustrial.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The steam nozzle (MOD-468, stage 3) — the far end of the cooling loop.
 *
 * <p><b>Why the exhaust is a block and not a rule.</b> Water that boils has to go somewhere. Letting
 * steam simply vanish inside the column would make the loop half a loop: the player would plumb water
 * in and never think about it again. Making the steam a fluid that has to be piped out and released
 * turns cooling into an actual circuit with two ends, and gives the room its silhouette — pipes going
 * in low, pipes coming out high, and something venting at the end of them.
 *
 * <p><b>It has to face open air.</b> Steam is released into the block in front; if that block is solid
 * the nozzle stalls, the line behind it backs up and the reactor heats. No error text says so, and
 * none is needed — a nozzle buried in a wall does nothing, which is exactly what a real one would do.
 *
 * <p><b>Nothing consumes the steam yet, and that is deliberate.</b> Stage 5 replaces this block with a
 * turbine at the same place in the same circuit; a player who plumbs an exhaust today does not rebuild
 * anything then. Venting first, harvesting later — the pipework is the part that has to be right.
 */
public class SteamNozzleBlock extends BaseEntityBlock {

	public static final MapCodec<SteamNozzleBlock> CODEC = simpleCodec(SteamNozzleBlock::new);

	/** Which way the mouth points. Set from the face the player clicked, so it always faces outward. */
	public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;

	public SteamNozzleBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends SteamNozzleBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	/**
	 * The designer's smoke filter (MOD-1038): twelve pixels square and the whole block long, its collar on the surface
	 * behind it and its cap at the far face. Not a cube: a player walking past an exhaust bank must not snag on the
	 * four empty pixels round it, which the BLOCK_STANDARDS sweep checks for a {@code noOcclusion} block.
	 *
	 * <p>FACING is the clicked face, so the filter always grows away from the surface it was placed against; the
	 * collar's pixel inside that surface is drawn only, never collided with.
	 */
	private static final VoxelShape[] SHAPES = new VoxelShape[Direction.values().length];

	static {
		VoxelShape vertical = Block.box(2, 0, 2, 14, 16, 14);
		SHAPES[Direction.DOWN.ordinal()] = vertical;
		SHAPES[Direction.UP.ordinal()] = vertical;
		SHAPES[Direction.NORTH.ordinal()] = Block.box(2, 2, 0, 14, 14, 16);
		SHAPES[Direction.SOUTH.ordinal()] = SHAPES[Direction.NORTH.ordinal()];
		SHAPES[Direction.WEST.ordinal()] = Block.box(0, 2, 2, 16, 14, 14);
		SHAPES[Direction.EAST.ordinal()] = SHAPES[Direction.WEST.ordinal()];
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
			CollisionContext context) {
		return SHAPES[state.getValue(FACING).ordinal()];
	}

	/**
	 * Points away from the surface it was placed against — {@code getClickedFace()} is the face of the
	 * neighbour being clicked, so the mouth ends up sticking out into the open rather than into the
	 * block the player just aimed at.
	 */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getClickedFace());
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new SteamNozzleBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
			BlockEntityType<T> type) {
		if (level.isClientSide() || type != ModContent.STEAM_NOZZLE_BE.get()) {
			return null;
		}
		// Server only. The plume is spawned with ServerLevel.sendParticles, which broadcasts it to
		// everyone in range on its own — so the steam level never has to be synced to clients at all.
		return (world, pos, blockState, entity) ->
				((SteamNozzleBlockEntity) entity).tick(world, pos, blockState);
	}
}
