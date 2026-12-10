package dev.alaindustrial.compat;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.sounds.BlockSoundCollection;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Vanilla sounds whose spelling changed between the Minecraft lines (MOD-703, MOD-1059, ADR-036). Every line has a
 * twin of this class with the same names and signatures; only the bodies and the constants' types differ.
 *
 * <p><b>Sound events.</b> Callers get a plain {@link SoundEvent} and use the {@code playSound} overload that takes
 * one, which every line has.
 *
 * <p><b>Block sound sets.</b> The constants below are what a block declaration hands to
 * {@code BlockBehaviour.Properties.sound(...)} and to a {@code BlockSetType}; each line types them as its own sound
 * handle, so the declarations read {@code .sound(LineSounds.METAL)} on every line. A set keeps the name of the
 * 26.3 {@code SoundType} constant it replaces, whatever vanilla calls it now.
 *
 * <p><b>This twin: Minecraft 26.4</b>, where {@code SoundType} became the data-driven registry
 * {@code minecraft:block_sound_set}: a block names a set by {@link ResourceKey} ({@link BlockSoundSets}), and the
 * per-set sound events ({@code SoundEvents.WOOD_PLACE}, …) became one {@link BlockSoundCollection} per set.
 */
public final class LineSounds {

	public static final ResourceKey<BlockSoundSet> AMETHYST = BlockSoundSets.AMETHYST_BLOCK;
	public static final ResourceKey<BlockSoundSet> ANVIL = BlockSoundSets.ANVIL;
	public static final ResourceKey<BlockSoundSet> BAMBOO = BlockSoundSets.BAMBOO;
	public static final ResourceKey<BlockSoundSet> BASALT = BlockSoundSets.BASALT;
	public static final ResourceKey<BlockSoundSet> CALCITE = BlockSoundSets.CALCITE;
	public static final ResourceKey<BlockSoundSet> CHAIN = BlockSoundSets.CHAIN;
	public static final ResourceKey<BlockSoundSet> COPPER = BlockSoundSets.COPPER;
	public static final ResourceKey<BlockSoundSet> DEEPSLATE = BlockSoundSets.DEEPSLATE;
	public static final ResourceKey<BlockSoundSet> GLASS = BlockSoundSets.GLASS;
	public static final ResourceKey<BlockSoundSet> GRASS = BlockSoundSets.GRASS;
	public static final ResourceKey<BlockSoundSet> GRAVEL = BlockSoundSets.GRAVEL;
	public static final ResourceKey<BlockSoundSet> IRON = BlockSoundSets.IRON;
	public static final ResourceKey<BlockSoundSet> LANTERN = BlockSoundSets.LANTERN;
	public static final ResourceKey<BlockSoundSet> METAL = BlockSoundSets.METAL;
	public static final ResourceKey<BlockSoundSet> NETHERITE_BLOCK = BlockSoundSets.NETHERITE_BLOCK;
	public static final ResourceKey<BlockSoundSet> NETHERRACK = BlockSoundSets.NETHERRACK;
	public static final ResourceKey<BlockSoundSet> NETHER_ORE = BlockSoundSets.NETHER_ORE;
	public static final ResourceKey<BlockSoundSet> POLISHED_DEEPSLATE = BlockSoundSets.POLISHED_DEEPSLATE;
	public static final ResourceKey<BlockSoundSet> ROOTED_DIRT = BlockSoundSets.ROOTED_DIRT;
	public static final ResourceKey<BlockSoundSet> SAND = BlockSoundSets.SAND;
	public static final ResourceKey<BlockSoundSet> SCAFFOLDING = BlockSoundSets.SCAFFOLDING;
	public static final ResourceKey<BlockSoundSet> STONE = BlockSoundSets.STONE;
	public static final ResourceKey<BlockSoundSet> TUFF = BlockSoundSets.TUFF;
	public static final ResourceKey<BlockSoundSet> WOOD = BlockSoundSets.WOOD;
	public static final ResourceKey<BlockSoundSet> WOOL = BlockSoundSets.WOOL;

	private LineSounds() {
	}

	/**
	 * The sound set a block state names, comparable with {@code ==} against the constants above (resource keys are
	 * interned); {@code null} for a silent block. 26.4: {@code BlockState.getSounds()}, which needs no level.
	 */
	public static ResourceKey<BlockSoundSet> soundOf(BlockState state) {
		return state.getSounds().orElse(null);
	}

	/** The sound a hoe makes tilling soil. */
	public static SoundEvent hoeTill() {
		return SoundEvents.HOE_TILL.value();
	}

	/** The wood set's place sound ({@code block.wood.place}). */
	public static SoundEvent woodPlace() {
		return event(SoundEvents.WOOD.placeSound());
	}

	/** The wood set's hit sound ({@code block.wood.hit}). */
	public static SoundEvent woodHit() {
		return event(SoundEvents.WOOD.hitSound());
	}

	/** The wool set's break sound ({@code block.wool.break}). */
	public static SoundEvent woolBreak() {
		return event(SoundEvents.WOOL.breakSound());
	}

	/** The metal set's place sound ({@code block.metal.place}). */
	public static SoundEvent metalPlace() {
		return event(SoundEvents.METAL.placeSound());
	}

	/** The lodestone set's place sound ({@code block.lodestone.place}). */
	public static SoundEvent lodestonePlace() {
		return event(SoundEvents.LODESTONE.placeSound());
	}

	/** The amethyst block set's hit sound ({@code block.amethyst_block.hit}). */
	public static SoundEvent amethystBlockHit() {
		return event(SoundEvents.AMETHYST_BLOCK.hitSound());
	}

	/** Every set read here registers all five of its sounds, so an absent one is a vanilla change, not silence. */
	private static SoundEvent event(Optional<Holder<SoundEvent>> sound) {
		return sound.orElseThrow().value();
	}
}
