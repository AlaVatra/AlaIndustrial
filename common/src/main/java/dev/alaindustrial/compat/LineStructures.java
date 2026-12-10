package dev.alaindustrial.compat;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jspecify.annotations.Nullable;

/**
 * The structure-template manager, a template by id, a structure's biome check and the "is there a structure here"
 * test, whose API differs between the Minecraft lines (MOD-830, MOD-845, MOD-1059, ADR-036). Every line has a twin
 * of this class with the same signatures; only the bodies differ. The ALA town structure, the abandoned lab, the
 * town edit bench and their game tests reach all of them through it.
 *
 * <p><b>This twin: Minecraft 26.4</b>, where the server and the level name the manager
 * {@code getStructureTemplateManager()} and the check is the public
 * {@code GenerationContext.isValidBiome(GenerationStub)}, as on 26.3. What 26.4 changed (verified against the
 * 26.4 sources): {@code StructureTemplateManager.getOrCreate(Identifier)} is gone, its successor
 * {@code getOrEmpty(Identifier)} answers the shared {@code StructureTemplate.EMPTY} for a missing id instead of
 * caching a fresh empty template — the same answer for a reader, and nothing of ours writes into a looked-up
 * template; {@code StructureStart.INVALID_START} and {@code isValid()} are gone, {@code StructureManager} answers
 * {@code null} where it used to answer the invalid start. (26.3 keeps {@code getOrCreate} and
 * {@code isValid()}; 26.2 names the getter {@code getStructureManager()} and keeps the check a private static of
 * {@code Structure}, so its twin repeats the body.)
 */
public final class LineStructures {

	private LineStructures() {
	}

	/** The server's structure-template manager. */
	public static StructureTemplateManager templates(MinecraftServer server) {
		return server.getStructureTemplateManager();
	}

	/** The structure-template manager of the level's server. */
	public static StructureTemplateManager templates(ServerLevel level) {
		return level.getStructureTemplateManager();
	}

	/** The template {@code id}; an empty template (size zero, no blocks) when no such template exists. */
	public static StructureTemplate template(StructureTemplateManager templates, Identifier id) {
		return templates.getOrEmpty(id);
	}

	/**
	 * Whether {@code start} is a structure that is really there: not absent ({@code null} on 26.4) and with at
	 * least one piece (what the removed {@code StructureStart.isValid()} tested).
	 */
	public static boolean isValid(@Nullable StructureStart start) {
		return start != null && !start.getPieces().isEmpty();
	}

	/** Whether the biome at the start of {@code stub} is one the structure may generate in. */
	public static boolean isValidBiome(Structure.GenerationContext context, Structure.GenerationStub stub) {
		return context.isValidBiome(stub);
	}
}
