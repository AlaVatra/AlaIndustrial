package dev.alaindustrial.compat;

import java.util.function.IntFunction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.placement.PlacementContext;

/**
 * World-generation API that differs between the Minecraft lines (MOD-1059, ADR-036): the level of a placement
 * context, a height provider sampled for a structure start, and the generator's terrain column. Every line has a
 * twin of this class with the same signatures; only the bodies differ. The oil-lake filter and the ALA town
 * structure reach them through it.
 *
 * <p><b>This twin: Minecraft 26.4</b> (verified against the 26.4 sources):
 * <ul>
 * <li>{@code PlacementContext} is a record; its level is {@code level()} (26.3: {@code getLevel()}).</li>
 * <li>{@code WorldGenerationContext} is gone; {@code HeightProvider.sample} takes a
 * {@code VerticalAnchor.Context}, built from the generator and the height accessor exactly as vanilla
 * {@code JigsawStructure.findGenerationPoint} builds it (26.3: {@code new WorldGenerationContext(generator,
 * heightAccessor)}).</li>
 * <li>{@code NoiseColumn} moved to {@code levelgen} and no longer holds the default block: a solid noise cell
 * reads {@code NoiseColumn.SOLID}, which is {@code null}, because the noise settings lost {@code default_block}
 * and surface rules decide the solid block later. A reader of this facade gets {@link #SOLID_TERRAIN} (stone) for
 * such a cell, the overworld's former default block, so "is it air", "is it a fluid", "is it rock" keep their
 * 26.3 answers. Air and fluid cells (aquifer water and lava) are the real states, as on 26.3.</li>
 * </ul>
 */
public final class LineWorldgen {

	/** What a solid noise cell of the terrain column reads as: rock, neither air nor fluid. */
	public static final BlockState SOLID_TERRAIN = Blocks.STONE.defaultBlockState();

	private LineWorldgen() {
	}

	/** The level a placement modifier is asked about. */
	public static WorldGenLevel level(PlacementContext context) {
		return context.level();
	}

	/** One sample of {@code provider} for a structure start in the generator's vertical range. */
	public static int sampleHeight(HeightProvider provider, RandomSource random, ChunkGenerator generator,
			LevelHeightAccessor heightAccessor) {
		return provider.sample(random, VerticalAnchor.Context.from(generator, heightAccessor));
	}

	/**
	 * The generator's terrain column at ({@code x}, {@code z}), before surface rules, features and structures, as a
	 * reader of block states by world {@code y}; above and below the column it reads air.
	 */
	public static IntFunction<BlockState> baseColumn(ChunkGenerator generator, int x, int z,
			LevelHeightAccessor heightAccessor, RandomState randomState) {
		NoiseColumn column = generator.getBaseColumn(x, z, heightAccessor, randomState);
		return y -> {
			BlockState state = column.getBlock(y);
			return state == NoiseColumn.SOLID ? SOLID_TERRAIN : state;
		};
	}
}
