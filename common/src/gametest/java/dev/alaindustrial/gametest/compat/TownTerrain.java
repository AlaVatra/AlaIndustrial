package dev.alaindustrial.gametest.compat;

import dev.alaindustrial.compat.LineStructures;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.jspecify.annotations.Nullable;

/**
 * Version facade (ADR-036) for laying an ALA town out off the world's own generation, the way the town game tests
 * do (MOD-830): a noise state for a seed, its climate sampler, the noise biome at a quart position and
 * {@code Structure.generate}. The signatures are the same on both lines; the bodies are this line's.
 *
 * <p><b>This twin: Minecraft 26.4</b>, where the noise state of a bare settings object is
 * {@code RandomState.createForTesting} (26.3's {@code create}, the same body: vertical anchors from the settings),
 * the sampler is built with {@code createClimateSampler(SamplerContext.EMPTY_UNCACHED)}, a biome source answers
 * through {@code createResolver(sampler)}, and {@code Structure.generate} no longer takes the reference count and
 * answers {@code null} where 26.3 answered the invalid start (verified against the 26.4 sources). (26.3:
 * {@code RandomState.create}, a reference count of 0 before the level; 26.2 takes the settings first, reads the
 * state's {@code sampler()}, asks {@code getNoiseBiome(x, y, z, sampler)} and passes no sampler.)
 */
public final class TownTerrain {

	private TownTerrain() {
	}

	/** The noise state of {@code seed} for the noise settings {@code noise}. */
	public static RandomState randomState(RegistryAccess access, Holder<NoiseGeneratorSettings> noise, long seed) {
		return RandomState.createForTesting(access.lookupOrThrow(Registries.NOISE), seed, noise.value());
	}

	/** The climate sampler of {@code randomState}. */
	public static Climate.Sampler climate(RandomState randomState) {
		return randomState.createClimateSampler(SamplerContext.EMPTY_UNCACHED);
	}

	/** The noise biome {@code biomes} has at the quart position {@code (x, y, z)}. */
	public static Holder<Biome> noiseBiome(BiomeSource biomes, Climate.Sampler sampler, int x, int y, int z) {
		return biomes.createResolver(sampler).getNoiseBiome(x, y, z);
	}

	/**
	 * {@code structure} laid out in {@code chunk} as world generation would, with its own biome test; {@code null}
	 * when it finds no place there (test it with {@code LineStructures.isValid}).
	 */
	public static @Nullable StructureStart generate(ServerLevel level, Holder<Structure> structure,
			ChunkGenerator generator, BiomeSource biomes, Climate.Sampler sampler, RandomState randomState, long seed,
			ChunkPos chunk) {
		return structure.value().generate(structure, level.dimension(), level.registryAccess(), generator, biomes,
				sampler, randomState, LineStructures.templates(level), seed, chunk, level,
				structure.value().biomes()::contains);
	}
}
