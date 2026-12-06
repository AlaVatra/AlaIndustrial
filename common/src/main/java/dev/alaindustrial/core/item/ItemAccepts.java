package dev.alaindustrial.core.item;

import net.minecraft.world.item.ItemStack;

/**
 * Which items one item move may carry (MOD-641: the filters on the pipe faces at both ends of a route).
 *
 * <p>A type of its own rather than {@code Predicate<ItemStack>}: {@link ItemPort} and {@link ItemMover} are
 * exercised on the Minecraft-free L1 lane, and a generic argument naming {@code ItemStack} in their
 * signatures would stop that lane from compiling them. Naming this interface needs no Minecraft class
 * until something calls {@link #test}.
 */
@FunctionalInterface
public interface ItemAccepts {

	/** Lets every item through: a move with no filter on either end. */
	ItemAccepts ANY = Everything.INSTANCE;

	/** Whether {@code stack} may move. It is a view of one candidate: never keep it or change it. */
	boolean test(ItemStack stack);

	/**
	 * An enum, not a lambda: a lambda is bootstrapped with its {@code ItemStack} signature when this
	 * interface initialises.
	 */
	enum Everything implements ItemAccepts {
		INSTANCE;

		@Override
		public boolean test(ItemStack stack) {
			return true;
		}
	}
}
