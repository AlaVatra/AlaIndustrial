package dev.alaindustrial.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.alaindustrial.Industrialization;
import dev.alaindustrial.core.item.ItemFilter;
import dev.alaindustrial.item.misc.ItemPipeFilterItem;
import dev.alaindustrial.menu.ItemFilterMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The item-pipe filter's screen (MOD-641): a 3x3 grid of sample cells, the "only these / all except these"
 * switch beside it, the inventory below. Laid out like the electromagnet's filter, so a player who has set up
 * one recognises the other.
 *
 * <p>Everything it shows is read off the synced filter stack ({@link ItemFilterMenu#filter()}); clicks become
 * container buttons, and the server reads the sample off the cursor, so the client never tells it what item to
 * write.
 */
public class ItemFilterScreen extends AbstractContainerScreen<ItemFilterMenu> {

	public static final Identifier TEXTURE = Industrialization.id("textures/gui/container/item_pipe_filter.png");
	private static final int TEX_SIZE = 256;
	private static final int WIDTH = 176;
	private static final int HEIGHT = 166;

	/** Icon atlas: "only these" at (176,0), "all except these" at (192,0). */
	private static final int ICON_ALLOW_U = 176;
	private static final int ICON_DENY_U = 192;

	private static final int COLOR_HOVER = 0x40FFFFFF;
	private static final int TOOLTIP_WIDTH = 180;

	public ItemFilterScreen(ItemFilterMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
	}

	@Override
	protected void init() {
		super.init();
		this.inventoryLabelY = ItemFilterMenu.INV_Y - 11;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		int x = this.leftPos;
		int y = this.topPos;
		graphics.blit(GuiPipeline.TEXTURED, TEXTURE, x, y, 0, 0, WIDTH, HEIGHT, TEX_SIZE, TEX_SIZE);
		int u = this.menu.filter().allowList() ? ICON_ALLOW_U : ICON_DENY_U;
		graphics.blit(GuiPipeline.TEXTURED, TEXTURE, x + ItemFilterMenu.BUTTON_X + 2,
				y + ItemFilterMenu.BUTTON_Y + 2, u, 0, 16, 16, TEX_SIZE, TEX_SIZE);
	}

	@Override
	public void extractContents(GuiGraphicsExtractor graphics) {
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();
		super.extractContents(graphics);
		if (overButton(mouseX, mouseY)) {
			int bx = this.leftPos + ItemFilterMenu.BUTTON_X;
			int by = this.topPos + ItemFilterMenu.BUTTON_Y;
			graphics.fill(bx + 1, by + 1, bx + ItemFilterMenu.BUTTON - 1, by + ItemFilterMenu.BUTTON - 1, COLOR_HOVER);
		}
	}

	/** The slots as widgets whose tooltips wait for {@link #extractTooltip}, so this screen's own come first. */
	private List<OverlaySlotWidget> slotWidgets = List.of();

	@Override
	protected void updateSlotWidgets() {
		this.slotWidgets = OverlaySlotWidget.build(this.menu.slots, slot -> true, this.minecraft, this.imageWidth,
				this.leftPos, this.topPos, OverlaySlotWidget.NEVER_COVERED);
		setSlotWidgets(List.<SlotWidget>copyOf(this.slotWidgets));
	}

	/** The frame, then this screen's tooltips in their own order (26.4 no longer has a tooltip hook). */
	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		extractTooltip(graphics, graphics.mouseX(), graphics.mouseY());
	}

	private void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		ItemFilter filter = this.menu.filter();
		int cell = cellAt(mouseX, mouseY);
		if (cell >= 0) {
			// Instead of vanilla's item tooltip: a cell is a rule, and the lines say how to change it.
			if (this.menu.getCarried().isEmpty()) {
				cellTooltip(graphics, mouseX, mouseY, filter, cell);
			}
			return;
		}
		if (overButton(mouseX, mouseY)) {
			tooltip(graphics, mouseX, mouseY,
					Component.translatable(filter.allowList()
							? "gui.alaindustrial.item_pipe_filter.mode_allow"
							: "gui.alaindustrial.item_pipe_filter.mode_deny"),
					Component.translatable(filter.allowList()
							? "gui.alaindustrial.item_pipe_filter.mode_allow.hint"
							: "gui.alaindustrial.item_pipe_filter.mode_deny.hint").withStyle(ChatFormatting.GRAY),
					Component.translatable("gui.alaindustrial.item_pipe_filter.click_to_switch")
							.withStyle(ChatFormatting.DARK_GRAY));
			return;
		}
		OverlaySlotWidget.extractTooltips(slotWidgets, graphics);
	}

	private void cellTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, ItemFilter filter, int cell) {
		ItemStack shown = filter.cell(cell).stack();
		if (shown.isEmpty()) {
			tooltip(graphics, mouseX, mouseY, Component.translatable("gui.alaindustrial.item_pipe_filter.cell_empty"),
					Component.translatable("gui.alaindustrial.item_pipe_filter.cell_empty.hint")
							.withStyle(ChatFormatting.GRAY));
			return;
		}
		tooltip(graphics, mouseX, mouseY, shown.getHoverName(),
				Component.translatable("gui.alaindustrial.item_pipe_filter.cell_clear.hint")
						.withStyle(ChatFormatting.DARK_GRAY));
	}

	private void tooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, Component... lines) {
		List<FormattedCharSequence> wrapped = new ArrayList<>();
		for (Component line : lines) {
			wrapped.addAll(this.font.split(line, TOOLTIP_WIDTH));
		}
		graphics.setTooltipForNextFrame(this.font, wrapped, mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int button = event.button();
		if (this.minecraft != null && this.minecraft.gameMode != null
				&& (button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_RIGHT)) {
			int containerId = this.menu.containerId;
			if (overButton(event.x(), event.y())) {
				this.minecraft.gameMode.handleInventoryButtonClick(containerId, ItemFilterMenu.BUTTON_LIST_MODE);
				return true;
			}
			int cell = cellAt(event.x(), event.y());
			if (cell >= 0) {
				// The cursor's item becomes the sample; an empty cursor clears the cell. The server reads the cursor.
				this.minecraft.gameMode.handleInventoryButtonClick(containerId, ItemFilterMenu.BUTTON_CELL + cell);
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	private boolean overButton(double mx, double my) {
		int size = ItemFilterMenu.BUTTON;
		return isHovering(ItemFilterMenu.BUTTON_X, ItemFilterMenu.BUTTON_Y, size, size, mx, my);
	}

	/** Index of the sample cell under the cursor, or -1. */
	public int cellAt(double mx, double my) {
		for (int i = 0; i < ItemPipeFilterItem.CELLS; i++) {
			int cx = ItemFilterMenu.CELL_X + (i % ItemFilterMenu.CELL_COLUMNS) * ItemFilterMenu.STRIDE;
			int cy = ItemFilterMenu.CELL_Y + (i / ItemFilterMenu.CELL_COLUMNS) * ItemFilterMenu.STRIDE;
			if (isHovering(cx, cy, 16, 16, mx, my)) {
				return i;
			}
		}
		return -1;
	}
}
