package dev.alaindustrial.core.item;
import dev.alaindustrial.core.energy.EnergyTransactions;

/** Loss-free transactional item transfer shared by both loaders. */
public final class ItemMover {
	private ItemMover() {
	}

	/** Move up to {@code maxAmount}; the loader port performs its native atomic move. */
	public static int move(ItemPort from, ItemPort to, int maxAmount) {
		return move(from, to, maxAmount, ItemAccepts.ANY);
	}

	/** Move up to {@code maxAmount} of the items {@code accepts} lets through (MOD-641: a pipe-face filter). */
	public static int move(ItemPort from, ItemPort to, int maxAmount, ItemAccepts accepts) {
		if (from == null || to == null || maxAmount <= 0) {
			return 0;
		}
		int[] moved = {0};
		EnergyTransactions.get().runCommitting(txn -> {
			moved[0] = from.moveTo(to, maxAmount, accepts, txn);
		});
		return moved[0];
	}
}
