package dev.alaindustrial.menu;

import dev.alaindustrial.block.entity.ItemPipeBlockEntity;
import dev.alaindustrial.core.item.ItemFilter;
import dev.alaindustrial.item.misc.ItemPipeFilterItem;
import dev.alaindustrial.registry.ModContent;
import java.util.function.UnaryOperator;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The screen of an item-pipe filter attachment (MOD-641): nine sample cells and the "only these / all except
 * these" switch, over the player's inventory. One menu for both places a filter is set up — the stack in the
 * hand, and a filter already fitted on a pipe face.
 *
 * <h2>Where the filter is</h2>
 * Nothing travels in the open packet (that needs a different API on each loader). The server knows its
 * {@link Host}; the client does not need to: the server keeps a copy of the filter stack in one hidden slot of
 * this menu, vanilla syncs that slot like any other, and the client reads the cells off it. So the same client
 * menu serves a filter in the hand and one on a pipe, and the screen owns no state of its own.
 *
 * <h2>Cells</h2>
 * Ghost slots, the magnet filter's pattern: they show the samples and never hold an item. A click on one is
 * not a slot click — the screen turns it into a container button and the server reads the item off the cursor.
 *
 * <h2>A filter in the hand stays put</h2>
 * While the screen is open the stack it edits cannot be picked up, thrown or swapped away — the edits are
 * written into that very stack.
 */
public class ItemFilterMenu extends AbstractContainerMenu {

	// --- layout, in screen pixels; the atlas (tools/gen_item_pipe_filter_gui.py) is drawn to the same numbers ---
	public static final int CELL_X = 62;
	public static final int CELL_Y = 17;
	public static final int CELL_COLUMNS = 3;
	public static final int STRIDE = 18;
	public static final int BUTTON_X = 124;
	public static final int BUTTON_Y = 33;
	public static final int BUTTON = 20;
	public static final int INV_X = 8;
	public static final int INV_Y = 84;
	public static final int HOTBAR_Y = 142;

	// --- slot index ranges ---
	public static final int PLAYER_SLOT_START = 0;
	public static final int PLAYER_SLOT_END = PLAYER_SLOT_START + 36;
	public static final int CELL_SLOT_START = PLAYER_SLOT_END;
	public static final int PROXY_SLOT = CELL_SLOT_START + ItemPipeFilterItem.CELLS;

	// --- container buttons. Part of the wire format: append, never renumber. ---
	/** {@code BUTTON_CELL + i}: set cell {@code i} from the cursor; an empty cursor clears it. */
	public static final int BUTTON_CELL = 0;
	public static final int BUTTON_LIST_MODE = 32;

	/** Where the edited filter lives on the server; {@code null} on the client. */
	@Nullable
	private final Host host;
	/** Inventory slot of the filter in the hand this screen edits, or -1. */
	private final int lockedSlot;
	/** The server's copy of the filter stack, synced to the client through {@link #PROXY_SLOT}. */
	private final SimpleContainer proxy = new SimpleContainer(1);

	/** The client side, and the factory the menu type is registered with. */
	public ItemFilterMenu(int syncId, Inventory inventory) {
		this(syncId, inventory, null, heldFilterSlot(inventory.player));
	}

	private ItemFilterMenu(int syncId, Inventory inventory, @Nullable Host host, int lockedSlot) {
		super(ModContent.ITEM_FILTER_MENU.get(), syncId);
		this.host = host;
		this.lockedSlot = lockedSlot;
		if (host != null) {
			proxy.setItem(0, host.stack().copy());
		}
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				addPlayerSlot(inventory, col + row * 9 + 9, INV_X + col * STRIDE, INV_Y + row * STRIDE);
			}
		}
		for (int col = 0; col < 9; col++) {
			addPlayerSlot(inventory, col, INV_X + col * STRIDE, HOTBAR_Y);
		}
		Container cells = new CellView(this);
		for (int i = 0; i < ItemPipeFilterItem.CELLS; i++) {
			addSlot(new CellSlot(cells, i, CELL_X + (i % CELL_COLUMNS) * STRIDE, CELL_Y + (i / CELL_COLUMNS) * STRIDE));
		}
		addSlot(new HiddenSlot(proxy));
	}

	/** The screen for the filter in {@code inventory}'s player's hand (server side). */
	public static ItemFilterMenu forHand(int syncId, Inventory inventory) {
		int slot = heldFilterSlot(inventory.player);
		return new ItemFilterMenu(syncId, inventory, slot < 0 ? null : new HandHost(inventory, slot), slot);
	}

	/** The screen for the filter fitted on {@code face} of {@code pipe} (server side). */
	public static ItemFilterMenu forPipe(int syncId, Inventory inventory, ItemPipeBlockEntity pipe, Direction face) {
		return new ItemFilterMenu(syncId, inventory, new PipeHost(pipe, face), -1);
	}

	private void addPlayerSlot(Inventory inventory, int index, int x, int y) {
		Slot.Section section = index < 9 ? Slot.Section.HOTBAR : Slot.Section.INVENTORY;
		addSlot(index == lockedSlot ? new LockedSlot(inventory, index, x, y, section)
				: new Slot(inventory, index, x, y, section));
	}

	/**
	 * Inventory slot of the filter in the player's hand: the main hand first, then the off-hand, or -1. The
	 * same rule the right-click follows, so both sides lock the stack that opened the screen.
	 */
	public static int heldFilterSlot(Player player) {
		Inventory inventory = player.getInventory();
		int selected = inventory.getSelectedSlot();
		if (inventory.getItem(selected).getItem() instanceof ItemPipeFilterItem) {
			return selected;
		}
		return inventory.getItem(Inventory.SLOT_OFFHAND).getItem() instanceof ItemPipeFilterItem
				? Inventory.SLOT_OFFHAND : -1;
	}

	/** The filter this screen shows — the synced copy, the same on both sides. */
	public ItemFilter filter() {
		return ItemPipeFilterItem.filterOf(proxy.getItem(0));
	}

	private void edit(UnaryOperator<ItemFilter> change) {
		if (host == null) {
			return;
		}
		ItemStack current = host.stack();
		if (current.isEmpty()) {
			return;
		}
		ItemStack next = current.copy();
		ItemPipeFilterItem.setFilter(next, change.apply(ItemPipeFilterItem.filterOf(next)));
		host.write(next);
		proxy.setItem(0, next.copy());
	}

	/** Put {@code sample} into cell {@code cell} (empty clears it). */
	public void setCell(int cell, ItemStack sample) {
		if (cell >= 0 && cell < ItemPipeFilterItem.CELLS) {
			edit(f -> f.withCell(cell, sample));
		}
	}

	@Override
	public boolean clickMenuButton(Player clicker, int buttonId) {
		if (host == null || host.stack().isEmpty()) {
			return false;
		}
		if (buttonId >= BUTTON_CELL && buttonId < BUTTON_CELL + ItemPipeFilterItem.CELLS) {
			setCell(buttonId - BUTTON_CELL, getCarried());
			return true;
		}
		if (buttonId == BUTTON_LIST_MODE) {
			edit(f -> f.withAllowList(!f.allowList()));
			return true;
		}
		return false;
	}

	/**
	 * Refresh the synced copy before vanilla compares slots: a second player at the same pipe, or the filter
	 * being taken off, changes the stack without passing through this menu.
	 */
	@Override
	public void broadcastChanges() {
		if (host != null) {
			ItemStack live = host.stack();
			if (!ItemStack.matches(live, proxy.getItem(0))) {
				proxy.setItem(0, live.copy());
			}
		}
		super.broadcastChanges();
	}

	// --- clicks: the cells and the edited stack stay put -----------------------------------------

	@Override
	public void clicked(int slotId, int button, ContainerInput input, Player clicker) {
		if (input == ContainerInput.SWAP && swapTouchesLockedStack(slotId, button)) {
			return;
		}
		if (slotId >= CELL_SLOT_START && slotId <= PROXY_SLOT) {
			// Cells are edited only through container buttons; the hidden copy is never a click target.
			return;
		}
		super.clicked(slotId, button, input, clicker);
	}

	/** A number-key or off-hand-key swap that would move the edited filter out of its slot. */
	private boolean swapTouchesLockedStack(int slotId, int button) {
		if (lockedSlot < 0) {
			return false;
		}
		if (slotId >= 0 && slotId < slots.size() && slots.get(slotId) instanceof LockedSlot) {
			return true;
		}
		// button is the hotbar index (0-8), or 40 for the off-hand key.
		return button == lockedSlot || (button == Inventory.SLOT_OFFHAND && lockedSlot == Inventory.SLOT_OFFHAND);
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
		return isPlayerSlot(slot) && super.canTakeItemForPickAll(stack, slot);
	}

	@Override
	public boolean canDragTo(Slot slot) {
		return isPlayerSlot(slot) && super.canDragTo(slot);
	}

	private static boolean isPlayerSlot(Slot slot) {
		return !(slot instanceof CellSlot) && !(slot instanceof LockedSlot) && !(slot instanceof HiddenSlot);
	}

	/** Shift-click moves between the inventory and the hotbar; nothing goes into a cell. */
	@Override
	public ItemStack quickMoveStack(Player clicker, int index) {
		if (index < PLAYER_SLOT_START || index >= PLAYER_SLOT_END) {
			return ItemStack.EMPTY;
		}
		Slot slot = slots.get(index);
		if (!slot.hasItem() || !slot.mayPickup(clicker)) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack original = stack.copy();
		int hotbarStart = PLAYER_SLOT_START + 27;
		boolean moved = index < hotbarStart
				? moveItemStackTo(stack, hotbarStart, PLAYER_SLOT_END, false)
				: moveItemStackTo(stack, PLAYER_SLOT_START, hotbarStart, false);
		if (!moved) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return original;
	}

	@Override
	public boolean stillValid(Player clicker) {
		return host == null || host.stillValid(clicker);
	}

	// --- hosts ------------------------------------------------------------------------------------

	/** Where the filter being edited lives, on the server. */
	private interface Host {
		/** The live filter stack, or empty once it is gone. */
		ItemStack stack();

		/** Replace the filter stack with {@code next} (same item, edited list). */
		void write(ItemStack next);

		boolean stillValid(Player player);
	}

	/** A filter in an inventory slot of the player who opened the screen. */
	private record HandHost(Inventory inventory, int slot) implements Host {
		@Override
		public ItemStack stack() {
			ItemStack stack = inventory.getItem(slot);
			return stack.getItem() instanceof ItemPipeFilterItem ? stack : ItemStack.EMPTY;
		}

		@Override
		public void write(ItemStack next) {
			ItemStack live = stack();
			if (live.isEmpty()) {
				return;
			}
			// Written onto the live stack (its count stays), so a stack of filters is set up at once.
			ItemPipeFilterItem.setFilter(live, ItemPipeFilterItem.filterOf(next));
			// The off-hand is not one of this menu's slots; the player's own menu carries it to the client.
			if (slot == Inventory.SLOT_OFFHAND && inventory.player instanceof ServerPlayer serverPlayer) {
				serverPlayer.inventoryMenu.broadcastChanges();
			}
		}

		@Override
		public boolean stillValid(Player player) {
			return !stack().isEmpty();
		}
	}

	/** A filter fitted on one face of an item pipe. */
	private record PipeHost(ItemPipeBlockEntity pipe, Direction face) implements Host {
		@Override
		public ItemStack stack() {
			return pipe.isRemoved() ? ItemStack.EMPTY : pipe.filterStack(face);
		}

		@Override
		public void write(ItemStack next) {
			if (!pipe.isRemoved() && pipe.hasFilter(face)) {
				pipe.setFilterStack(face, next);
			}
		}

		@Override
		public boolean stillValid(Player player) {
			return !pipe.isRemoved() && pipe.hasFilter(face)
					&& player.isWithinBlockInteractionRange(pipe.getBlockPos(), 4.0);
		}
	}

	// --- slots ------------------------------------------------------------------------------------

	/** The edited filter's own inventory slot: shown, but it cannot be taken, replaced or swapped away. */
	public static final class LockedSlot extends Slot {
		LockedSlot(Container container, int index, int x, int y, Slot.Section section) {
			super(container, index, x, y, section);
		}

		@Override
		public boolean mayPickup(Player player) {
			return false;
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return false;
		}
	}

	/** A sample cell: shows a copy, never holds an item. */
	public static final class CellSlot extends Slot {
		CellSlot(Container cells, int index, int x, int y) {
			super(cells, index, x, y, Slot.Section.CONTAINER);
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return false;
		}

		@Override
		public boolean mayPickup(Player player) {
			return false;
		}
	}

	/** The synced copy of the filter stack: never drawn, never clicked, never a shift-click target. */
	private static final class HiddenSlot extends Slot {
		HiddenSlot(Container proxy) {
			super(proxy, 0, -1000, -1000, Slot.Section.CONTAINER);
		}

		@Override
		public boolean isActive() {
			return false;
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return false;
		}

		@Override
		public boolean mayPickup(Player player) {
			return false;
		}
	}

	/** Read-only view of the filter's cells, as one-item stacks. */
	private static final class CellView extends SimpleContainer {
		private final ItemFilterMenu menu;

		CellView(ItemFilterMenu menu) {
			super(ItemPipeFilterItem.CELLS);
			this.menu = menu;
		}

		@Override
		public ItemStack getItem(int index) {
			return menu.filter().cell(index).stack();
		}

		@Override
		public void setItem(int index, ItemStack stack) {
			// The server's copy of a cell arrives here on the client; the cell is derived from the synced
			// filter stack, which arrives with it, so there is nothing to store.
		}

		@Override
		public ItemStack removeItem(int index, int count) {
			return ItemStack.EMPTY;
		}

		@Override
		public ItemStack removeItemNoUpdate(int index) {
			return ItemStack.EMPTY;
		}
	}
}
