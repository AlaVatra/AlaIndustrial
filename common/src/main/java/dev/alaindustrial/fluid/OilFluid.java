package dev.alaindustrial.fluid;

import dev.alaindustrial.entity.OilSlimeConversion;
import dev.alaindustrial.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * Oil (MOD-238) — the mod's first custom fluid, structured exactly like vanilla
 * {@code WaterFluid}/{@code LavaFluid}: since Minecraft 26.4 one fluid whose states carry {@code source}
 * and {@code level} (the 26.3 {@code Source}/{@code Flowing} pair is gone, MOD-1059). Its bucket, pickup
 * sound and explosion resistance are {@link Fluid.Properties} declared in {@code ModFluidsManifest};
 * the liquid block goes through the loader-neutral {@link ModContent} facade and is only read at runtime,
 * never during class init.
 *
 * <p>Balance (PERFORMANCE.md): viscous — tick delay {@value #TICK_DELAY}, slope find distance 2,
 * drop-off 2 (water is 5/4/1, Overworld lava 30/2/2). {@link #canConvertToSource} is hard
 * {@code false}: two oil sources never form a third, so a worldgen deposit is finite (the anti-dup
 * decision of the visible-lakes model). Entities inside oil are dragged down to a wade — see
 * {@link #entityInside}.
 */
public class OilFluid extends FlowingFluid {

	/**
	 * Ticks between spread steps. Water is 5 and Overworld lava is 30; oil is deliberately slower
	 * than lava, which is the whole read of the material — a crude that oozes rather than runs.
	 *
	 * <p><b>Invariant:</b> must stay ABOVE {@code OilLiquidBlock.IGNITE_DELAY_TICKS} (10), or oil
	 * re-floods a burnt cell before the next one catches and a chain burn dies after one block.
	 * Raising this value is safe for that invariant; lowering it below 10 is not.
	 */
	public static final int TICK_DELAY = 40;

	public OilFluid(Fluid.Properties properties) {
		super(properties);
	}

	// MOD-498 — deprecated by NeoForge only; vanilla does not mark it. NeoForge points at its own
	// canConvertToSource(FluidState, ServerLevel, BlockPos), but the no-position form stays
	// protected abstract in both, so it MUST be implemented either way. Oil never forms infinite
	// sources, so the answer is a constant and the position-aware overload could not differ.
	@SuppressWarnings("deprecation")
	@Override
	protected boolean canConvertToSource(ServerLevel level) {
		return false;
	}

	@Override
	protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
		BlockEntity blockEntity = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
		Block.dropResources(state, level, pos, blockEntity);
	}

	@Override
	public int getSlopeFindDistance(LevelReader level) {
		return 2;
	}

	@Override
	public BlockState createLegacyBlock(FluidState fluidState) {
		return ModContent.OIL_BLOCK.get().defaultBlockState()
				.setValue(LiquidBlock.LEVEL, getLegacyLevel(fluidState));
	}

	@Override
	public int getDropOff(LevelReader level) {
		return 2;
	}

	@Override
	public int getTickDelay(LevelReader level) {
		return TICK_DELAY;
	}

	/**
	 * Hands crude oil's immersion physics to the shared implementation (MOD-496).
	 *
	 * <p>{@code Fluid#entityInside} is the loader-neutral, side-neutral seat for the effect:
	 * {@code Entity.checkInsideBlocks} fires it on BOTH sides, so client and server damp motion
	 * identically and the local player never fights a server correction. The numbers, the held-jump
	 * ascent and the idempotence guard all live in {@link FluidImmersion} now, so diesel and fuel oil
	 * get the same treatment from the same code — before MOD-496 the mechanic was written here and
	 * reachable only from here, which is exactly why the other two fluids shipped without it.
	 *
	 * <p>The obvious alternative — NeoForge's {@code FluidType.motionScale} — works again since
	 * 26.2.0.67 (the {@code IEntityExtension} fluid integration was re-implemented upstream in
	 * 26.2.0.49-beta; it was dead code on 26.2.0.8-beta, when this was written), but it is
	 * NeoForge-only and Fabric has no equivalent at all. Using it would make the two loaders damp
	 * motion differently, so {@code motionScale} stays 0 and the effect stays here — see
	 * {@code ModFluidsNeoForge} (MOD-495).
	 *
	 * <p>The same seat counts a slime's soak on the server: a slime that stands in crude oil long enough
	 * turns into an oil slime (MOD-767, {@link OilSlimeConversion}).
	 */
	@Override
	protected void entityInside(Level level, BlockPos pos, Entity entity,
			InsideBlockEffectApplier effectApplier) {
		super.entityInside(level, pos, entity, effectApplier);
		FluidImmersion.applyEntityInside(level, pos, entity);
		if (level instanceof ServerLevel server) {
			OilSlimeConversion.soak(server, pos, entity);
		}
	}

	@Override
	public boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, FluidState other,
			Direction direction) {
		return direction == Direction.DOWN && !other.is(this);
	}
}
