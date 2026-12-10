package dev.alaindustrial.mixin;

import dev.alaindustrial.fluid.LegacyFluidIds;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Reads the fluid ids of 26.3 that Minecraft 26.4 removed as the fluids they became (MOD-1059), so a world
 * saved on 26.3 keeps its liquids, tanks and items.
 *
 * <p><b>What it covers.</b> Every lookup of a fluid by id goes through these six methods of the one fluid
 * registry: {@code byNameCodec}/{@code holderByNameCodec} (a chunk's scheduled fluid ticks, item components,
 * anything decoded by codec) call {@code get(Identifier)}; a tank or pipe that saved its fluid as a string
 * calls {@code getValue(Identifier)}; Fabric's check of the content a world was saved with calls
 * {@code containsKey(Identifier)}. The legacy id {@code alaindustrial:flowing_oil} is rewritten to
 * {@code alaindustrial:oil} (and vanilla's {@code minecraft:flowing_water}, which Mojang's DataFixer renames
 * only in chunk ticks, to {@code minecraft:water}) before the method looks, so each of them answers as for the
 * current fluid. The table is {@link LegacyFluidIds}; registration is untouched (it writes the maps directly,
 * not through these methods), and so is every other registry.
 *
 * <p><b>Why a mixin and not a loader API.</b> NeoForge has registry aliases ({@code DeferredRegister#addAlias})
 * but Fabric has neither aliases nor a DataFixer API, and the two loaders must load an old world the same way
 * (ADR-054). On NeoForge, whose patched registry also resolves aliases at the head of these methods, this runs
 * first and leaves NeoForge nothing to resolve.
 *
 * <p><b>Cost.</b> One reference comparison on the registry key for every lookup in every registry; the table
 * is consulted only for a fluid id whose path starts with {@code flowing_}.
 *
 * <p>Registered in {@code alaindustrial.mixins.json} ({@code required: true}): without it an old world drops
 * the fluid ticks of every flowing cell of the mod's liquids, and on Fabric warns of missing content.
 */
@Mixin(MappedRegistry.class)
public abstract class RegistryLegacyFluidIdMixin {

	@ModifyVariable(method = {
			"getValue(Lnet/minecraft/resources/Identifier;)Ljava/lang/Object;",
			"get(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;",
			"containsKey(Lnet/minecraft/resources/Identifier;)Z"},
			at = @At("HEAD"), argsOnly = true)
	private Identifier alaindustrial$legacyFluidId(Identifier id) {
		if (((Registry<?>) (Object) this).key() != Registries.FLUID) {
			return id;
		}
		return LegacyFluidIds.current(id);
	}

	@ModifyVariable(method = {
			"getValue(Lnet/minecraft/resources/ResourceKey;)Ljava/lang/Object;",
			"get(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;",
			"containsKey(Lnet/minecraft/resources/ResourceKey;)Z"},
			at = @At("HEAD"), argsOnly = true)
	private ResourceKey<?> alaindustrial$legacyFluidKey(ResourceKey<?> key) {
		if (((Registry<?>) (Object) this).key() != Registries.FLUID) {
			return key;
		}
		return LegacyFluidIds.current(key);
	}
}
