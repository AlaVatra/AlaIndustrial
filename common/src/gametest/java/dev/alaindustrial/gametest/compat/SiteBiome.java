package dev.alaindustrial.gametest.compat;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Version facade (ADR-036) for painting one biome over a whole chunk, the way {@code /fillbiome} does, so a
 * gametest that builds its own site does not depend on the biome the lane's test world happens to have
 * there (the two lines' gametest worlds are generated differently). The signature of {@link #fill} is the
 * same on both lines; the body is this line's.
 *
 * <p><b>This twin: Minecraft 26.4</b>, where {@code ChunkAccess.fillBiomesFromNoise} is gone and the chunk is
 * painted by {@code fillBiomes(BiomeResolver)}, the call vanilla {@code FillBiomeCommand} makes; the resolver's one
 * abstract method is {@code getBiome(int, int, int)} (verified against the 26.4 sources). A constant resolver
 * ignores the coordinates, so the result is the 26.3 one.
 */
public final class SiteBiome {

	private SiteBiome() {}

	/** Every biome cell of {@code chunk} becomes {@code biome}; the chunk is marked for saving. */
	public static void fill(ServerLevel level, ChunkAccess chunk, Holder<Biome> biome) {
		chunk.fillBiomes((x, y, z) -> biome);
		chunk.markUnsaved();
	}
}
