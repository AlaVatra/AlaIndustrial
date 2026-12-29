package dev.alaindustrial.block.entity;

import dev.alaindustrial.Config;
import dev.alaindustrial.advancement.JournalMilestone;
import dev.alaindustrial.core.energy.EnergyTier;
import dev.alaindustrial.menu.MaceratorMenu;
import dev.alaindustrial.recipe.AlaProcessingRecipe;
import dev.alaindustrial.recipe.ProcessingRecipeInput;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.registry.ModCriteria;
import dev.alaindustrial.registry.ModRecipes;
import dev.alaindustrial.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * LV macerator (spec: alaindustrial:macerator) — grinds one ore item into dust, spending EU.
 * Recipes are real vanilla recipes ({@link ModRecipes#MACERATION}) loaded from
 * {@code data/<ns>/recipe/maceration/*.json}; the input may be an item or a tag (R-14/R-15).
 *
 * <p>Behaviour lives in {@link AbstractProcessingMachineBlockEntity}; this class only declares the
 * recipe source, default duration, buffer and menu.
 */
public final class MaceratorBlockEntity extends AbstractProcessingMachineBlockEntity implements MenuProvider {
	/** Input slot index — re-export of the shared processing-machine slot 0. */
	public static final int INPUT_SLOT = 0;
	/** Output slot index — re-export of the shared processing-machine slot 1. */
	public static final int OUTPUT_SLOT = 1;

	private final RecipeManager.CachedCheck<ProcessingRecipeInput, AlaProcessingRecipe> recipeCheck =
			checkFor(ModRecipes.MACERATION);

	public MaceratorBlockEntity(BlockPos pos, BlockState state) {
		super(ModContent.MACERATOR_BE.get(), pos, state, EnergyTier.LV, Config.maceratorBuffer,
				() -> Config.maceratorDuration);
	}

	@Override
	protected RecipeSolution resolveInput(ServerLevel level, ItemStack input) {
		AlaProcessingRecipe recipe = lookupKind(recipeCheck, level, input);
		return recipe != null ? RecipeSolution.of(recipe) : RecipeSolution.empty();
	}

	@Override
	protected void onOperationInput(Level level, ItemStack input) {
		if (input.is(ModTags.Items.C_RAW_MATERIALS) || input.is(ModTags.Items.C_ORES)) {
			ModCriteria.fireJournalMilestone(level, getOwner(), JournalMilestone.ORE_CRUSHED);
		}
	}

	@Override
	public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
		return new MaceratorMenu(syncId, inventory, this, ContainerLevelAccess.create(getLevel(), getBlockPos()));
	}
}
