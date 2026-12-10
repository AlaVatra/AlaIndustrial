package dev.alaindustrial.compat;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.Item;

/**
 * The boat item over a boat entity type (MOD-1059, ADR-036). Every line has a twin of this class with the same
 * signature; only the body differs.
 *
 * <p><b>This twin: Minecraft 26.4</b>, where {@code BoatItem} no longer takes the entity type: the type travels in
 * the item's {@code minecraft:entity_data} component, set by {@code Item.Properties#spawns}, as vanilla's own
 * {@code Items.registerBoat} does. No {@code dispensed(...)} here: the mod's chest boats are dropped by a dispenser,
 * as on the older lines.
 */
public final class LineBoats {

	private LineBoats() {
	}

	/** A boat item that places {@code type}. */
	public static Item boatItem(EntityType<? extends AbstractBoat> type, Item.Properties props) {
		return new BoatItem(props.spawns(type));
	}
}
