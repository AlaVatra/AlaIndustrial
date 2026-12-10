package dev.alaindustrial.core.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Drops the experience a block gives when it is broken by something that is not a survival player's hand (Quarry 1.0,
 * MOD-952): the quarry breaks as its owner in creative mode, which drops none, and then asks for it here.
 *
 * <p>Vanilla - and Fabric and Forge with it - pops an ore's experience in {@code spawnAfterBreak}. NeoForge moved it
 * out into {@code getExpDrop}, which its own break path reads, so {@code spawnAfterBreak} alone pops nothing there and
 * a quarry on NeoForge kept no experience ({@code quarry_up_experience} was red on that lane only). The default below
 * is the vanilla path; NeoForge installs its own. Same seam shape as {@link PlaceEvents}.
 */
public interface BlockExperience {

	/** Pops the experience {@code state} at {@code pos} gives when broken with {@code tool}, as orbs at the cell. */
	void drop(ServerLevel level, BlockPos pos, BlockState state, ItemStack tool);

	/** The vanilla path: {@code spawnAfterBreak} with its experience. */
	BlockExperience VANILLA = (level, pos, state, tool) -> state.spawnAfterBreak(level, pos, tool, true, null);

	BlockExperience[] INSTANCE = {VANILLA};

	static void install(BlockExperience impl) {
		INSTANCE[0] = impl;
	}

	static BlockExperience get() {
		return INSTANCE[0];
	}
}
