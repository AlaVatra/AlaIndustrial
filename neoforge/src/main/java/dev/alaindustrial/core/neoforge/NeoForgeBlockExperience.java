package dev.alaindustrial.core.neoforge;

import dev.alaindustrial.core.world.BlockExperience;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.state.BlockState;

/**
 * NeoForge's side of {@link BlockExperience} (MOD-952): the same sum NeoForge's {@code BlockDropsEvent} makes - the
 * block's {@code getExpDrop}, then the tool's enchantments (silk touch takes it to nothing) - popped as orbs at the
 * cell.
 * {@code spawnAfterBreak} still runs, without experience, for what else a break leaves (a silverfish from an infested
 * block).
 */
public final class NeoForgeBlockExperience implements BlockExperience {

	@Override
	public void drop(ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
		state.spawnAfterBreak(level, pos, tool, false, null);
		int points = EnchantmentHelper.processBlockExperience(level, tool,
				state.getExpDrop(level, pos, null, null, tool));
		if (points > 0) {
			state.getBlock().popExperience(level, pos, points);
		}
	}
}
