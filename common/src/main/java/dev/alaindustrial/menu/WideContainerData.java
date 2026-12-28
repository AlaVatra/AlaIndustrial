package dev.alaindustrial.menu;

import net.minecraft.world.inventory.ContainerData;

/**
 * A menu's channels on the wire: every 32-bit channel of {@code channels} travels as two 16-bit data slots
 * (MOD-1061). Vanilla's {@code ClientboundContainerSetDataPacket} writes a data slot with {@code writeShort},
 * so a single slot turned the quarry's 40 000 EU into −25 536 on Fabric.
 *
 * <p>A menu hands this to {@code addDataSlots} and keeps reading its own {@code channels}: the block entity
 * declares a channel once, with its real value (ADR-042), and nobody scales or splits one by hand. Slots
 * {@code 0..n-1} carry the low halves at the channels' own indices, slots {@code n..2n-1} the high halves.
 * A half that holds still is not sent again, so a channel of small numbers costs one extra packet, on opening.
 * Both sides build the same menu class, so the layout always agrees.
 */
public record WideContainerData(ContainerData channels) implements ContainerData {

	private static final int LOW_MASK = 0xFFFF;

	@Override
	public int get(int slot) {
		int count = channels.getCount();
		return slot < count ? (short) channels.get(slot) : channels.get(slot - count) >> Short.SIZE;
	}

	@Override
	public void set(int slot, int value) {
		int count = channels.getCount();
		if (slot < count) {
			channels.set(slot, channels.get(slot) & ~LOW_MASK | value & LOW_MASK);
		} else {
			channels.set(slot - count, value << Short.SIZE | channels.get(slot - count) & LOW_MASK);
		}
	}

	@Override
	public int getCount() {
		return 2 * channels.getCount();
	}
}
