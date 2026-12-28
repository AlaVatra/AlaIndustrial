package dev.alaindustrial.gametest;

import java.util.List;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.RemoteSlot;
import net.minecraft.world.item.ItemStack;

/**
 * The way a menu's numbers take from the server to the client, without a client (MOD-1061): the data slots
 * vanilla would send on opening, each cut to the signed 16 bits of {@code ClientboundContainerSetDataPacket}
 * ({@code writeShort} / {@code readShort}). A test that copies {@code ContainerData} values straight into the
 * client menu skips the cut, and that is how a quarry of 40 000 EU shipped reading −25 536.
 */
final class MenuWire {

	private MenuWire() {}

	/** Opens {@code server} for a viewer: its data slots, cut to 16 bits, arrive in the {@code client} menu. */
	static void open(AbstractContainerMenu server, AbstractContainerMenu client) {
		int[] slots = dataSlots(server);
		for (int i = 0; i < slots.length; i++) {
			client.setData(i, (short) slots[i]);
		}
	}

	/** What the menu sends a joining viewer as its data slots: vanilla's {@code sendInitialData}. */
	static int[] dataSlots(AbstractContainerMenu menu) {
		int[][] sent = new int[1][];
		menu.setSynchronizer(new ContainerSynchronizer() {
			@Override
			public void sendInitialData(AbstractContainerMenu m, List<ItemStack> items, ItemStack carried,
					int[] dataSlots) {
				sent[0] = dataSlots.clone();
			}

			@Override
			public void sendSlotChange(AbstractContainerMenu m, int slot, ItemStack stack) {}

			@Override
			public void sendCarriedChange(AbstractContainerMenu m, ItemStack stack) {}

			@Override
			public void sendDataChange(AbstractContainerMenu m, int slot, int value) {}

			@Override
			public RemoteSlot createSlot() {
				return RemoteSlot.PLACEHOLDER;
			}
		});
		return sent[0] == null ? new int[0] : sent[0];
	}

	/** The 32-bit channels behind a menu's data slots: the low halves first, then the high ones. */
	static int[] channels(AbstractContainerMenu menu) {
		int[] slots = dataSlots(menu);
		int[] channels = new int[slots.length / 2];
		for (int i = 0; i < channels.length; i++) {
			channels[i] = slots[channels.length + i] << Short.SIZE | slots[i] & 0xFFFF;
		}
		return channels;
	}
}
