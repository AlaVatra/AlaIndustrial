package dev.alaindustrial.block.entity;

import dev.alaindustrial.advancement.DieselMilestone;
import dev.alaindustrial.registry.ModCriteria;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;

/**
 * The diesel chain's step that a generator's own tick raises (MOD-261): "First Fuel". The million is counted by the
 * owner's career statistics ({@code ModCriteria.fireFuelMillionIfReached}), as the geothermal one is.
 *
 * <p>The step goes to the generator's owner while they are online; a generator with no owner (the {@code /ala demo}
 * stand, a structure) credits nobody.
 */
final class DieselAdvancements {

	/**
	 * Generators that already sent "First Fuel" to an online owner since they loaded: a guard against asking the
	 * advancement system twenty times a second, not a record of the award, so it is not saved.
	 */
	private static final Set<DieselGeneratorBlockEntity> FIRST_FUEL_SENT =
			Collections.newSetFromMap(new WeakHashMap<>());

	private DieselAdvancements() {
	}

	/** {@code generator} burnt liquid fuel into EU this tick. */
	static void fuelBurnt(ServerLevel level, DieselGeneratorBlockEntity generator) {
		UUID owner = generator.getOwner();
		if (owner == null || level.getServer().getPlayerList().getPlayer(owner) == null) {
			return;
		}
		if (FIRST_FUEL_SENT.add(generator)) {
			ModCriteria.fireDieselMilestone(level, owner, DieselMilestone.FIRST_FUEL);
		}
	}
}
