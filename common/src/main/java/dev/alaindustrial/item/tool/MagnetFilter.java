package dev.alaindustrial.item.tool;

import dev.alaindustrial.core.item.ItemFilter;
import dev.alaindustrial.registry.ModDataComponents;
import net.minecraft.world.item.ItemStack;

/**
 * Where the magnet filter module (MOD-592) keeps its settings: an {@link ItemFilter} in the
 * {@code alaindustrial:magnet_filter} component of the MODULE's stack, so a filter moved to another magnet
 * takes its list with it. The list and its rule live in {@link ItemFilter} (MOD-641); this class is only
 * the magnet's cell count and the stack access.
 */
public final class MagnetFilter {

	/** Cells the magnet's filter shows. */
	public static final int CELLS = 16;

	private MagnetFilter() {
	}

	/** The filter settings on a filter-module stack. */
	public static ItemFilter of(ItemStack module) {
		return module.getOrDefault(ModDataComponents.MAGNET_FILTER.get(), ItemFilter.EMPTY);
	}

	/** Write {@code filter} onto a filter-module stack; a fresh filter removes the component. */
	public static void set(ItemStack module, ItemFilter filter) {
		if (filter.equals(ItemFilter.EMPTY)) {
			module.remove(ModDataComponents.MAGNET_FILTER.get());
		} else {
			module.set(ModDataComponents.MAGNET_FILTER.get(), filter);
		}
	}
}
