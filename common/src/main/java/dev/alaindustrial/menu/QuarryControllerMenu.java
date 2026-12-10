package dev.alaindustrial.menu;

import dev.alaindustrial.block.entity.BlockBreakerBlockEntity;
import dev.alaindustrial.block.entity.QuarryControllerBlockEntity;
import dev.alaindustrial.block.entity.QuarryControllerBlockEntity.Channel;
import dev.alaindustrial.block.entity.quarry.QuarryExtras;
import dev.alaindustrial.block.entity.quarry.QuarryFrameLayout;
import dev.alaindustrial.block.entity.quarry.QuarryWorkStatus;
import dev.alaindustrial.core.structure.QuarryFrameScan;
import dev.alaindustrial.registry.ModContent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * The quarry controller's window (MOD-951): the drill bit's slot, the 27-slot buffer the haul goes into, and the
 * channels the screen writes the work from — the cycle's state, the frame's first broken rule, the layer and how far
 * it is done. The panel is taller than a machine's (244 pixels) to hold the gauges and the buffer above the player's
 * inventory.
 */
public class QuarryControllerMenu extends MachineMenu {

	public static final int BIT_SLOT_X = 32;
	public static final int BIT_SLOT_Y = 41;
	public static final int BUFFER_X = 8;
	public static final int BUFFER_Y = 94;
	public static final int INVENTORY_Y = 162;
	public static final int HOTBAR_Y = 220;
	public static final int IMAGE_HEIGHT = 244;
	/** The button that steps the redstone mode (MOD-952). */
	public static final int BUTTON_REDSTONE_MODE = 0;
	/** The button that hands the kept experience to the player (Quarry 1.0). */
	public static final int BUTTON_TAKE_EXPERIENCE = 1;
	/** Button ids {@code [BUTTON_FILTER_BASE, +9)} write junk filter cell {@code i} from the carried stack. */
	public static final int BUTTON_FILTER_BASE = 10;
	/** Button ids {@code [BUTTON_PROJECTION_BASE, +6)}: the frame ghost's changes, in ProjectionChange order. */
	public static final int BUTTON_PROJECTION_BASE = 30;
	/** The junk filter's ghost cells sit on the middle row of the buffer, which the filter view hides. */
	public static final int FILTER_Y = BUFFER_Y + 18;
	/** How far from its frame the player may stand with the screen open, in blocks. */
	private static final double REACH_FROM_FRAME = 8.0D;

	/** The controller on the server side; {@code null} in the client's stub. */
	private final QuarryControllerBlockEntity controller;
	/** The junk filter's cells: the controller's on the server, a mirror the sync fills on the client. */
	private final Container filter;
	/** Menu index of the first filter cell; they come after every slot the base class lays out. */
	private int filterStart;
	/** What the buffer's place on screen shows (client only): the buffer, the junk filter or the frame ghost. */
	public enum View {
		BUFFER, FILTER, PROJECTION
	}

	private View view = View.BUFFER;

	public QuarryControllerMenu(int syncId, Inventory playerInventory, QuarryControllerBlockEntity be,
			ContainerLevelAccess access) {
		super(ModContent.QUARRY_CONTROLLER_MENU.get(), syncId, playerInventory, be, be.getDataAccess(), access,
				ModContent.QUARRY_CONTROLLER.get());
		this.controller = be;
		this.filter = be.extras.filter();
		addFilterSlots();
	}

	public QuarryControllerMenu(int syncId, Inventory playerInventory) {
		super(ModContent.QUARRY_CONTROLLER_MENU.get(), syncId, playerInventory,
				clientStub(QuarryControllerBlockEntity.SLOT_COUNT + UPGRADE_SLOT_COUNT,
						QuarryControllerBlockEntity.DATA_COUNT),
				ModContent.QUARRY_CONTROLLER.get());
		this.controller = null;
		this.filter = new SimpleContainer(QuarryExtras.FILTER_SLOTS);
		addFilterSlots();
	}

	/** The filter's ghost cells, appended after the base class's groups so its index arithmetic holds. */
	private void addFilterSlots() {
		filterStart = slots.size();
		for (int i = 0; i < QuarryExtras.FILTER_SLOTS; i++) {
			addSlot(new AssemblerMenu.GhostSlot(filter, i, BUFFER_X + i * 18, FILTER_Y, () -> view == View.FILTER));
		}
	}

	/** Client: what the buffer's place shows. */
	public void setView(View shown) {
		view = shown;
	}

	public View view() {
		return view;
	}

	public boolean filterView() {
		return view == View.FILTER;
	}

	/** The filter cell {@code i}'s menu index. */
	public int filterSlotIndex(int i) {
		return filterStart + i;
	}

	/** The panel's bottom arm takes the quarry's module (Quarry 1.0). */
	@Override
	protected UpgradeSlotKind upgradeSlotKind(int i) {
		return i == QuarryControllerBlockEntity.BOTTOM_ARM ? UpgradeSlotKind.QUARRY_MODULE : super.upgradeSlotKind(i);
	}

	/** A ghost cell is never moved: it is a picture of an item, not one. */
	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		if (index >= filterStart) {
			return ItemStack.EMPTY;
		}
		return super.quickMoveStack(player, index);
	}

	/**
	 * The screen opens from any block of the formed frame (MOD-951), and the controller sits in a head seven blocks
	 * up: the vanilla rule, a few blocks from the controller itself, shut the screen the moment a player standing at
	 * the frame's foot opened it. It stays open while the player is within reach of the frame instead.
	 */
	@Override
	public boolean stillValid(Player player) {
		if (controller == null) {
			return super.stillValid(player);
		}
		QuarryFrameLayout frame = controller.layout();
		if (controller.isRemoved() || frame == null) {
			return super.stillValid(player);
		}
		AABB reach = new AABB(frame.minX(), frame.baseY(), frame.minZ(), frame.maxX() + 1, frame.headY() + 4,
				frame.maxZ() + 1).inflate(REACH_FROM_FRAME);
		return reach.contains(player.position());
	}

	@Override
	public boolean clickMenuButton(Player player, int buttonId) {
		if (controller == null || !(player instanceof ServerPlayer)) {
			return super.clickMenuButton(player, buttonId);
		}
		if (buttonId == BUTTON_REDSTONE_MODE) {
			controller.setRedstoneMode(controller.redstoneMode().next());
			return true;
		}
		if (buttonId == BUTTON_TAKE_EXPERIENCE) {
			return controller.giveExperience(player);
		}
		QuarryControllerBlockEntity.ProjectionChange[] changes = QuarryControllerBlockEntity.ProjectionChange.values();
		if (buttonId >= BUTTON_PROJECTION_BASE && buttonId < BUTTON_PROJECTION_BASE + changes.length) {
			controller.changeProjection(changes[buttonId - BUTTON_PROJECTION_BASE]);
			return true;
		}
		if (buttonId >= BUTTON_FILTER_BASE && buttonId < BUTTON_FILTER_BASE + QuarryExtras.FILTER_SLOTS) {
			// The item is the one the server sees on the cursor; an empty cursor clears the cell.
			controller.extras.setFilterCell(buttonId - BUTTON_FILTER_BASE, getCarried());
			return true;
		}
		return super.clickMenuButton(player, buttonId);
	}

	public BlockBreakerBlockEntity.RedstoneMode redstoneMode() {
		return BlockBreakerBlockEntity.RedstoneMode.byOrdinal(channel(Channel.REDSTONE));
	}

	/** The drill's heat and the water tank, per mille of their scale. */
	public int heatPermille() {
		return channel(Channel.HEAT_PERMILLE);
	}

	public int waterPermille() {
		return channel(Channel.WATER_PERMILLE);
	}

	@Override
	protected void addMachineSlots() {
		addSlot(new Slot(machine, QuarryControllerBlockEntity.BIT_SLOT, BIT_SLOT_X, BIT_SLOT_Y, Slot.Section.CONTAINER) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return machine instanceof QuarryControllerBlockEntity be
						? be.canPlaceItem(QuarryControllerBlockEntity.BIT_SLOT, stack)
						: QuarryControllerBlockEntity.isDrillBit(stack);
			}

			@Override
			public int getMaxStackSize(ItemStack stack) {
				return 1;
			}
		});
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				int slot = QuarryControllerBlockEntity.BUFFER_START + row * 9 + col;
				addSlot(new Slot(machine, slot, BUFFER_X + col * 18, BUFFER_Y + row * 18, Slot.Section.CONTAINER) {
					@Override
					public boolean mayPlace(ItemStack stack) {
						return false; // the buffer is output only
					}

					@Override
					public boolean isActive() {
						return view == View.BUFFER; // the filter or the ghost takes the buffer's place on screen
					}
				});
			}
		}
	}

	@Override
	protected int playerInventoryY() {
		return INVENTORY_Y;
	}

	@Override
	protected int hotbarY() {
		return HOTBAR_Y;
	}

	public QuarryWorkStatus workStatus() {
		return QuarryWorkStatus.byOrdinal(channel(Channel.STATUS));
	}

	public QuarryFrameScan.Status frameStatus() {
		int ordinal = channel(Channel.FRAME_STATUS);
		QuarryFrameScan.Status[] all = QuarryFrameScan.Status.values();
		return ordinal >= 0 && ordinal < all.length ? all[ordinal] : QuarryFrameScan.Status.UNSCANNED;
	}

	public int layer() {
		return channel(Channel.LAYER);
	}

	public int layers() {
		return channel(Channel.LAYERS);
	}

	public int layerPermille() {
		return channel(Channel.LAYER_PERMILLE);
	}

	public int waterMb() {
		return channel(Channel.WATER_MB);
	}

	public int spanX() {
		return channel(Channel.SPAN_X);
	}

	public int spanZ() {
		return channel(Channel.SPAN_Z);
	}

	public int tier() {
		return channel(Channel.TIER);
	}

	/** The height of the layer being dug. */
	public int layerY() {
		return channel(Channel.LAYER_Y);
	}

	public int minutesLeft() {
		return channel(Channel.MINUTES_LEFT);
	}

	public int experience() {
		return channel(Channel.EXPERIENCE);
	}

	public boolean projectionShown() {
		return channel(Channel.PROJECTION_SHOWN) != 0;
	}

	public int projectionAlong() {
		return channel(Channel.PROJECTION_ALONG);
	}

	public int projectionAcross() {
		return channel(Channel.PROJECTION_ACROSS);
	}

	public int projectionTurn() {
		return channel(Channel.PROJECTION_TURN);
	}

	/** Where the frame's first broken rule is. */
	public int problemX() {
		return channel(Channel.PROBLEM_X);
	}

	public int problemY() {
		return channel(Channel.PROBLEM_Y);
	}

	public int problemZ() {
		return channel(Channel.PROBLEM_Z);
	}

	/** Cells left to dig, counted as if none were air: the layers left times the pit's area. */
	public long cellsLeft() {
		if (layers() <= 0) {
			return 0L;
		}
		double layersLeft = layers() - layer() + (1000 - layerPermille()) / 1000.0D;
		return Math.max(0L, Math.round((long) spanX() * spanZ() * layersLeft));
	}
}
