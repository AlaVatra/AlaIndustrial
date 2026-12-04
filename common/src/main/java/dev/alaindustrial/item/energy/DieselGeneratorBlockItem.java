package dev.alaindustrial.item.energy;

import dev.alaindustrial.client.tooltip.ItemTooltip;
import dev.alaindustrial.core.tooltip.TooltipRole;
import dev.alaindustrial.core.tooltip.TooltipUnits;
import dev.alaindustrial.item.fluid.FluidDisplayNames;
import dev.alaindustrial.item.fluid.FluidTankContents;
import dev.alaindustrial.registry.ModDataComponents;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

/**
 * Item form of the diesel generator: says which fuel a broken generator carries and how much (MOD-261). The machine
 * lines still come from the block's own description; this adds the one line only the stack knows.
 */
public final class DieselGeneratorBlockItem extends BlockItem {
	public DieselGeneratorBlockItem(Block block, Properties properties) {
		super(block, properties);
	}

	// Soft-deprecated by vanilla, but still the hook for a line computed per stack (see FluidTankBlockItem).
	@SuppressWarnings("deprecation")
	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
			Consumer<Component> adder, TooltipFlag flag) {
		FluidTankContents contents = stack.get(ModDataComponents.FLUID_TANK_CONTENTS.get());
		if (contents == null) {
			return;
		}
		new ItemTooltip()
				.stat(TooltipRole.FLUID, "tooltip.alaindustrial.diesel_generator.stored_fuel",
						TooltipUnits.MILLIBUCKETS, FluidDisplayNames.of(contents.fluid().value()), contents.amount())
				.emit(adder);
	}
}
