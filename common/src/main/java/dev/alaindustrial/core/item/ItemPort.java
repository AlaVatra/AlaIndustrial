package dev.alaindustrial.core.item;
import dev.alaindustrial.core.energy.EnergyPort;

/**
 * Loader-neutral, transactional view of a sided item inventory.  Item pipes use this interface
 * instead of importing Fabric Transfer API or NeoForge's transfer handler directly.
 */
public interface ItemPort {

	/**
	 * Move up to {@code maxAmount} of the items {@code accepts} lets through into another port, in the
	 * supplied outer transaction. Implementations delegate to the loader's native atomic move helper and
	 * hand it {@code accepts} as its filter: an output-only inventory may reject refunds, so common code must
	 * never implement this as extract/insert/refund. {@code accepts} sees a one-item view of each candidate;
	 * it must not keep or change it.
	 */
	int moveTo(ItemPort target, int maxAmount, ItemAccepts accepts, EnergyPort.Txn txn);

	/** {@link #moveTo(ItemPort, int, ItemAccepts, EnergyPort.Txn)} with no filter. */
	default int moveTo(ItemPort target, int maxAmount, EnergyPort.Txn txn) {
		return moveTo(target, maxAmount, ItemAccepts.ANY, txn);
	}}
