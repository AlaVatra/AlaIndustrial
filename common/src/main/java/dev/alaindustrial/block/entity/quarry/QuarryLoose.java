package dev.alaindustrial.block.entity.quarry;

import dev.alaindustrial.core.quarry.QuarryDigOrder;
import dev.alaindustrial.mixin.ExperienceOrbAccessor;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * What a drilled tile leaves loose in the pit, taken in by the quarry (Quarry 1.0, MOD-952): the experience orbs an ore
 * spawns, and the items that fall when a block loses its support (a torch on the wall, a rail, a crop) or when the
 * drill kills a creature under it. Without this they lay in the pit and were lost to the player, who never goes down
 * there.
 *
 * <p>An item the junk filter names is thrown away; one that does not fit the buffer stays where it lies, so nothing is
 * destroyed that the player wanted.
 */
final class QuarryLoose {

	/** How far around the tile, and how far above and below its layer, the quarry gathers. */
	private static final double REACH = 1.0D;

	private QuarryLoose() {
	}

	/** Gathers the orbs and the items around {@code tile} into {@code host}. */
	static void gather(ServerLevel level, QuarryDigOrder.Tile tile, QuarryDigger.Host host) {
		AABB box = box(tile);
		long points = 0L;
		for (ExperienceOrb orb : level.getEntitiesOfClass(ExperienceOrb.class, box)) {
			// A merged orb carries its value once per count, as the mob trap reads it (MOD-822).
			points += (long) orb.getValue() * ((ExperienceOrbAccessor) orb).alaindustrial$getCount();
			orb.discard();
		}
		if (points > 0) {
			host.experience((int) Math.min(Integer.MAX_VALUE, points));
		}
		for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box)) {
			ItemStack stack = entity.getItem();
			if (stack.isEmpty()) {
				continue;
			}
			if (host.junk(stack)) {
				entity.discard();
				continue;
			}
			if (host.fits(List.of(stack))) {
				host.store(stack.copy());
				entity.discard();
			}
		}
	}

	private static AABB box(QuarryDigOrder.Tile tile) {
		double minX = Double.MAX_VALUE;
		double minZ = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE;
		double maxZ = -Double.MAX_VALUE;
		for (QuarryDigOrder.Cell cell : tile.cells()) {
			minX = Math.min(minX, cell.x());
			minZ = Math.min(minZ, cell.z());
			maxX = Math.max(maxX, cell.x() + 1);
			maxZ = Math.max(maxZ, cell.z() + 1);
		}
		return new AABB(minX - REACH, tile.y() - REACH, minZ - REACH, maxX + REACH, tile.y() + 1 + 2 * REACH,
				maxZ + REACH);
	}
}
