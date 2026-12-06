package dev.alaindustrial.block.entity;

import dev.alaindustrial.Config;
import dev.alaindustrial.core.energy.EnergyTier;
import dev.alaindustrial.menu.MetalFormerMenu;
import dev.alaindustrial.recipe.AlaProcessingRecipe;
import dev.alaindustrial.recipe.ProcessingRecipeInput;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.registry.ModRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.state.BlockState;

/**
 * LV metal former (MOD-382) — presses ingots into parts (four ingots into one gear) spending EU over the
 * configured number of ticks. Recipes are {@link ModRecipes#FORMING} JSONs under
 * {@code data/<ns>/recipe/forming/}; a portion recipe ({@code input_counts}) takes the whole portion at once.
 *
 * <p>Behaviour lives in {@link AbstractProcessingMachineBlockEntity}; this class only declares the
 * recipe source, duration, buffer and menu.
 */
public final class MetalFormerBlockEntity extends AbstractProcessingMachineBlockEntity implements MenuProvider {
	/** Input slot index — re-export of the shared processing-machine slot 0. */
	public static final int INPUT_SLOT = 0;
	/** Output slot index — re-export of the shared processing-machine slot 1. */
	public static final int OUTPUT_SLOT = 1;
	private final RecipeManager.CachedCheck<ProcessingRecipeInput, AlaProcessingRecipe> recipeCheck =
			checkFor(ModRecipes.FORMING);

	public MetalFormerBlockEntity(BlockPos pos, BlockState state) {
		super(ModContent.METAL_FORMER_BE.get(), pos, state, EnergyTier.LV, Config.machineBuffer,
				() -> Config.metalFormerDuration);
	}

	@Override
	protected RecipeSolution resolveInput(ServerLevel level, ItemStack input) {
		AlaProcessingRecipe recipe = lookupKind(recipeCheck, level, input);
		return recipe != null ? RecipeSolution.of(recipe) : RecipeSolution.empty();
	}

	@Override
	public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
		return new MetalFormerMenu(syncId, inventory, this, ContainerLevelAccess.create(getLevel(), getBlockPos()));
	}
}
