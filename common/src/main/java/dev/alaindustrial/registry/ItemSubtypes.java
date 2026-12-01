package dev.alaindustrial.registry;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.Item;

/**
 * Items the mod shows as several stacks that differ only by one data component (MOD-1036), with that component
 * declared once.
 *
 * <p>Both recipe viewers replay this list: JEI as a subtype ({@code AlaJeiPlugin.registerItemSubtypes}), REI as a
 * comparator on the value of the same component ({@code AlaReiCommonPlugin.registerItemComparators}). With it a
 * viewer lists every variant and looks up the recipes of the one in hand; without it JEI keeps one stack of each
 * item and REI mixes the recipes of all variants. The both-lane gametest
 * {@code CreativeTabCoverageScenarios.variantsAreDeclaredAsViewerSubtypes} fails on an item the mod tab shows
 * as variants and this list leaves out, and on an entry no tab shows as variants.
 *
 * <p>Suppliers, not values: the loaders bind {@link ModContent} and {@link ModDataComponents} after this class
 * may be read.
 */
public final class ItemSubtypes {

	/** An item whose variants are told apart by {@code component}. */
	public record Subtype(Supplier<Item> item, Supplier<DataComponentType<?>> component) {}

	public static final List<Subtype> SUBTYPES = List.of(
			// MOD-859: the three marked sheets of every built-in style.
			new Subtype(() -> ModContent.TOWN_HALL_PLAN_SHEET.get(), () -> ModDataComponents.PLAN_SHEET.get()),
			// MOD-859: the town hall plan of every style.
			new Subtype(() -> ModContent.RESTORATION_PLAN.get(), () -> ModDataComponents.RESTORATION_PLAN.get()),
			// MOD-862, MOD-892: the house and warehouse plans of every style.
			new Subtype(() -> ModContent.HOUSE_PLAN.get(), () -> ModDataComponents.RESTORATION_PLAN.get()));

	private ItemSubtypes() {}
}
