package dev.alaindustrial.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.alaindustrial.Industrialization;
import dev.alaindustrial.block.entity.BlockBreakerBlockEntity.RedstoneMode;
import dev.alaindustrial.block.entity.QuarryControllerBlockEntity;
import dev.alaindustrial.block.entity.quarry.QuarryWorkStatus;
import dev.alaindustrial.client.tooltip.TooltipRender;
import dev.alaindustrial.core.quarry.QuarryProjection;
import dev.alaindustrial.core.structure.QuarryFrameScan;
import dev.alaindustrial.core.tooltip.TooltipRole;
import dev.alaindustrial.core.tooltip.TooltipUnits;
import dev.alaindustrial.menu.QuarryControllerMenu;
import dev.alaindustrial.menu.QuarryControllerMenu.View;
import dev.alaindustrial.registry.ModContent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// size-justified: one window of a whole multiblock - the work, the heat and the water, and three views in the buffer's
// place (the buffer, the junk filter, the frame ghost) with their buttons and tooltips; split, each view would need the
// screen's frame, its fonts and its click routing handed to it.
/**
 * Screen of the quarry controller (MOD-951), in the mod's machine style ({@code tools/gen_quarry_controller_gui.py},
 * built from the Macerator's atlas). Top to bottom:
 * <ul>
 *   <li>the energy bar, the redstone button over the drill bit's slot, the work (layer, how much of it is dug, the
 *       cycle's state, the Macerator's drill track) and, at the right edge, the three view buttons: the junk filter,
 *       the experience, the frame ghost;</li>
 *   <li>the drill's heat and the water tank as two labelled bars, the reactor console's way (Quarry 1.0 round 2);</li>
 *   <li>the status row across the whole width: why the quarry stands, or the frame's broken rule and where;</li>
 *   <li>the 27-slot buffer - or, in its place, the junk filter or the frame ghost - above the player's inventory.</li>
 * </ul>
 *
 * <p>No text leaves its band: a line that would is shrunk to fit, a hint is wrapped (owner's round 2 of Quarry 1.0:
 * Russian ran over the buttons and past the frame).
 */
public class QuarryControllerScreen extends MachineScreen<QuarryControllerMenu> {
	private static final Identifier TEXTURE = Industrialization.id("textures/gui/container/quarry_controller.png");

	/** The info block right of the bit slot: the left edge of its text, its right edge and its rows. */
	public static final int INFO_X = 56;
	public static final int INFO_RIGHT = 146;
	public static final int LAYER_Y = 18;
	public static final int LAYER_DONE_Y = 28;
	public static final int CYCLE_Y = 38;

	/** The Macerator's drill-bit progress sprite: atlas u/v/w/h, then where its track lies in the frame. */
	private static final int DRILL_U = 176;
	private static final int DRILL_V = 44;
	private static final int DRILL_W = 25;
	private static final int DRILL_H = 9;
	public static final int DRILL_X = 56;
	public static final int DRILL_Y = 50;

	/** The heat and water gauges (round 2): a label over a bar, side by side under the work. */
	public static final int GAUGE_LABEL_Y = 68;
	public static final int GAUGE_BAR_Y = 75;
	public static final int GAUGE_BAR_H = 5;
	public static final int HEAT_X = 8;
	public static final int WATER_X = 80;
	public static final int GAUGE_W = 66;
	private static final float GAUGE_LABEL_SCALE = 0.75F;

	/** The status row: across the whole width, between the gauges and the buffer. */
	public static final MachineLayout.StatusBand STATUS_BAND = new MachineLayout.StatusBand(83, 8, 168);

	/** The redstone mode button, above the bit slot. */
	public static final int BUTTON_X = 31;
	public static final int BUTTON_Y = 18;
	public static final int BUTTON_SIZE = 20;
	/** Quarry 1.0: the three view buttons, a column at the right edge. */
	public static final int SIDE_BUTTON_X = 150;
	public static final int FILTER_BUTTON_Y = 16;
	public static final int XP_BUTTON_Y = 35;
	public static final int GHOST_BUTTON_Y = 54;
	public static final int SIDE_BUTTON_SIZE = 18;
	/** The ghost view's small buttons: their size, and the column their minus and plus stand in. */
	private static final int SMALL = 11;
	private static final int MINUS_X = 140;
	private static final int PLUS_X = 154;
	private static final int GHOST_ROW_STEP = 13;

	/** The gauges' colours: the reactor console's (fill green, then amber, then red; water teal). */
	private static final int FILL_GREEN = 0xFF3FA34D;
	private static final int FILL_AMBER = 0xFFE0A030;
	private static final int FILL_RED = 0xFFC8402F;
	private static final int FILL_TEAL = 0xFF2E9FB0;
	/** Heat per mille where the gauge turns amber: half the scale, where the drill starts to smoke. */
	private static final int HEAT_WARN = 500;

	public QuarryControllerScreen(QuarryControllerMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, 176, QuarryControllerMenu.IMAGE_HEIGHT);
		// The frame is taller than the vanilla default: the inventory caption follows the inventory down.
		this.inventoryLabelY = QuarryControllerMenu.INVENTORY_Y - 11;
	}

	@Override
	protected Identifier texture() {
		return TEXTURE;
	}

	@Override
	protected EnergyBarSpec energyBar() {
		return EnergyBarSpec.LEFT;
	}

	@Override
	protected void drawMachineFrame(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		blitStaticFrame(graphics);
		int max = this.menu.getMaxProgress();
		int progress = this.menu.getProgress();
		int filled = max > 0 ? Math.min(DRILL_W, progress * DRILL_W / max) : 0;
		if (progress > 0 && filled == 0) {
			filled = 1; // a started operation shows at once, not when the rounded fill reaches a pixel
		}
		if (filled > 0 && this.menu.workStatus().working()) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, this.leftPos + DRILL_X, this.topPos + DRILL_Y,
					(float) DRILL_U, (float) DRILL_V, filled, DRILL_H, TEX_SIZE, TEX_SIZE);
		}
	}

	@Override
	protected void drawGhostHints(GuiGraphicsExtractor graphics) {
		ghostHint(graphics, QuarryControllerBlockEntity.BIT_SLOT, new ItemStack(ModContent.QUARRY_DRILL_BIT.get()));
	}

	@Override
	protected void drawUnderPanels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		drawGauges(graphics);
		button(graphics, BUTTON_X, BUTTON_Y, BUTTON_SIZE, overButton(mouseX, mouseY), false,
				modeIcon(this.menu.redstoneMode()));
		button(graphics, SIDE_BUTTON_X, FILTER_BUTTON_Y, SIDE_BUTTON_SIZE, overFilterButton(mouseX, mouseY),
				this.menu.view() == View.FILTER, new ItemStack(Items.HOPPER));
		button(graphics, SIDE_BUTTON_X, XP_BUTTON_Y, SIDE_BUTTON_SIZE, overXpButton(mouseX, mouseY),
				this.menu.experience() > 0, new ItemStack(Items.EXPERIENCE_BOTTLE));
		button(graphics, SIDE_BUTTON_X, GHOST_BUTTON_Y, SIDE_BUTTON_SIZE, overGhostButton(mouseX, mouseY),
				this.menu.view() == View.PROJECTION, new ItemStack(Items.SPYGLASS));
		if (this.menu.view() == View.FILTER) {
			drawFilterView(graphics);
		} else if (this.menu.view() == View.PROJECTION) {
			drawGhostView(graphics, mouseX, mouseY);
		}
		QuarryWorkStatus status = this.menu.workStatus();
		if (this.menu.layers() > 0) {
			fitted(graphics, Component.translatable("gui.alaindustrial.quarry.layer",
					this.menu.layer(), this.menu.layers()), INFO_X, LAYER_Y, INFO_RIGHT);
			fitted(graphics, Component.translatable("gui.alaindustrial.quarry.layer_done",
					this.menu.layerPermille() / 10), INFO_X, LAYER_DONE_Y, INFO_RIGHT);
		}
		if (!status.isBlocking()) {
			fitted(graphics, Component.translatable(status.translationKey()), INFO_X, CYCLE_Y, INFO_RIGHT);
		}
	}

	/** The heat and the water: a label in the gauge's colour over a bar in a slot-edged trough. */
	private void drawGauges(GuiGraphicsExtractor graphics) {
		int heat = this.menu.heatPermille();
		boolean hot = this.menu.workStatus() == QuarryWorkStatus.OVERHEATED;
		int heatFill = hot || heat >= 900 ? FILL_RED : heat >= HEAT_WARN ? FILL_AMBER : FILL_GREEN;
		gauge(graphics, HEAT_X, Component.translatable("gui.alaindustrial.quarry.gauge.heat", heat / 10), heat,
				heatFill);
		gauge(graphics, WATER_X, Component.translatable("gui.alaindustrial.quarry.gauge.water",
				TooltipUnits.grouped(this.menu.waterMb())), this.menu.waterPermille(), FILL_TEAL);
	}

	private void gauge(GuiGraphicsExtractor graphics, int x, Component label, int permille, int fill) {
		int left = this.leftPos + x;
		int top = this.topPos + GAUGE_BAR_Y;
		graphics.pose().pushMatrix();
		graphics.pose().translate(left, this.topPos + GAUGE_LABEL_Y);
		float scale = Math.min(GAUGE_LABEL_SCALE, (float) GAUGE_W / Math.max(1, this.font.width(label)));
		graphics.pose().scale(scale, scale);
		graphics.text(this.font, label, 0, 0, GuiStyle.LABEL, false);
		graphics.pose().popMatrix();
		graphics.fill(left, top, left + GAUGE_W, top + GAUGE_BAR_H, GuiStyle.SLOT_EDGE);
		graphics.fill(left + 1, top + 1, left + GAUGE_W - 1, top + GAUGE_BAR_H - 1, GuiStyle.LEVEL_TRACK);
		int inner = GAUGE_W - 2;
		int width = Math.max(0, Math.min(inner, permille * inner / 1000));
		if (permille > 0 && width == 0) {
			width = 1;
		}
		if (width > 0) {
			graphics.fill(left + 1, top + 1, left + 1 + width, top + GAUGE_BAR_H - 1, fill);
		}
	}

	/** A square button with an item on it; {@code lit} marks it as the active one. */
	private void button(GuiGraphicsExtractor graphics, int x, int y, int size, boolean over, boolean lit,
			ItemStack icon) {
		int bx = this.leftPos + x;
		int by = this.topPos + y;
		boolean hot = over || lit;
		graphics.fill(bx, by, bx + size, by + size, hot ? GuiStyle.BUTTON_ACTIVE_EDGE : GuiStyle.SLOT_EDGE);
		graphics.fill(bx + 1, by + 1, bx + size - 1, by + size - 1, hot ? GuiStyle.BUTTON_ACTIVE : GuiStyle.BUTTON);
		int inset = (size - 16) / 2;
		graphics.item(icon, bx + inset, by + inset);
	}

	/**
	 * The junk filter in the buffer's place: its nine ghost cells are the middle row (the menu shows them, the buffer
	 * hides), the rows above and below are covered and carry what the cells do, wrapped to the frame.
	 */
	private void drawFilterView(GuiGraphicsExtractor graphics) {
		int left = QuarryControllerMenu.BUFFER_X - 1;
		int right = left + 9 * 18;
		int top = QuarryControllerMenu.BUFFER_Y - 1;
		cover(graphics, left, top, right, top + 18);
		cover(graphics, left, top + 36, right, top + 54);
		wrapped(graphics, Component.translatable("gui.alaindustrial.quarry.filter.title"), left + 1, top + 1,
				right - left - 2, 17);
		wrapped(graphics, Component.translatable("gui.alaindustrial.quarry.filter.hint"), left + 1, top + 37,
				right - left - 2, 17);
	}

	private void cover(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom) {
		graphics.fill(this.leftPos + left, this.topPos + top, this.leftPos + right, this.topPos + bottom,
				GuiStyle.PANEL);
	}

	/**
	 * {@code text} wrapped into {@code width} and set in a box {@code height} tall, centred on its lines; shrunk as a
	 * whole when even the wrapped lines do not fit.
	 */
	private void wrapped(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int height) {
		float scale = 1.0F;
		List<FormattedCharSequence> lines = this.font.split(text, width);
		while (lines.size() * this.font.lineHeight * scale > height && scale > 0.5F) {
			scale -= 0.05F;
			lines = this.font.split(text, Math.round(width / scale));
		}
		float block = lines.size() * this.font.lineHeight * scale;
		graphics.pose().pushMatrix();
		graphics.pose().translate(this.leftPos + x, this.topPos + y + Math.max(0.0F, (height - block) / 2.0F));
		graphics.pose().scale(scale, scale);
		for (int i = 0; i < lines.size(); i++) {
			graphics.text(this.font, lines.get(i), 0, i * this.font.lineHeight, GuiStyle.LABEL, false);
		}
		graphics.pose().popMatrix();
	}

	/** One line of text from {@code x} at {@code y} (screen-relative), shrunk to end by {@code right}. */
	private void fitted(GuiGraphicsExtractor graphics, Component text, int x, int y, int right) {
		int band = right - x;
		int width = this.font.width(text);
		float scale = width <= band ? 1.0F : (float) band / width;
		graphics.pose().pushMatrix();
		graphics.pose().translate(this.leftPos + x, this.topPos + y + (1.0F - scale) * this.font.lineHeight / 2.0F);
		graphics.pose().scale(scale, scale);
		graphics.text(this.font, text, 0, 0, GuiStyle.LABEL, false);
		graphics.pose().popMatrix();
	}

	private boolean overFilterButton(double mx, double my) {
		return over(mx, my, SIDE_BUTTON_X, FILTER_BUTTON_Y, SIDE_BUTTON_SIZE, SIDE_BUTTON_SIZE);
	}

	private boolean overXpButton(double mx, double my) {
		return over(mx, my, SIDE_BUTTON_X, XP_BUTTON_Y, SIDE_BUTTON_SIZE, SIDE_BUTTON_SIZE);
	}

	private boolean overGhostButton(double mx, double my) {
		return over(mx, my, SIDE_BUTTON_X, GHOST_BUTTON_Y, SIDE_BUTTON_SIZE, SIDE_BUTTON_SIZE);
	}

	/**
	 * The frame ghost in the buffer's place: whether it is shown, the two spans and the turn, each with its buttons;
	 * hovering the panel lists the blocks the frame takes.
	 */
	private void drawGhostView(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int left = QuarryControllerMenu.BUFFER_X - 1;
		int top = QuarryControllerMenu.BUFFER_Y - 1;
		cover(graphics, left, top, left + 9 * 18, top + 54);
		Component shown = Component.translatable(this.menu.projectionShown()
				? "gui.alaindustrial.quarry.projection.on" : "gui.alaindustrial.quarry.projection.off");
		Component[] rows = {
			Component.translatable("gui.alaindustrial.quarry.projection.title", shown),
			Component.translatable("gui.alaindustrial.quarry.projection.along", this.menu.projectionAlong()),
			Component.translatable("gui.alaindustrial.quarry.projection.across", this.menu.projectionAcross()),
			Component.translatable("gui.alaindustrial.quarry.projection.turn", this.menu.projectionTurn() * 90),
		};
		for (int row = 0; row < rows.length; row++) {
			int y = top + 2 + row * GHOST_ROW_STEP;
			fitted(graphics, rows[row], left + 3, y + 2, MINUS_X - 3);
			if (row == 0 || row == 3) {
				String key = row == 3 ? "turn" : this.menu.projectionShown() ? "off" : "on";
				smallButton(graphics, PLUS_X, y, "gui.alaindustrial.quarry.projection.button." + key, mouseX, mouseY);
			} else {
				smallButton(graphics, MINUS_X, y, "gui.alaindustrial.quarry.projection.button.less", mouseX, mouseY);
				smallButton(graphics, PLUS_X, y, "gui.alaindustrial.quarry.projection.button.more", mouseX, mouseY);
			}
		}
	}

	/** A small button at {@code (x, y)} (screen-relative) labelled by the lang key {@code key}. */
	private void smallButton(GuiGraphicsExtractor graphics, int x, int y, String key, int mouseX, int mouseY) {
		int bx = this.leftPos + x;
		int by = this.topPos + y;
		boolean hot = mouseX >= bx && mouseX < bx + SMALL && mouseY >= by && mouseY < by + SMALL;
		graphics.fill(bx, by, bx + SMALL, by + SMALL, hot ? GuiStyle.BUTTON_ACTIVE_EDGE : GuiStyle.SLOT_EDGE);
		graphics.fill(bx + 1, by + 1, bx + SMALL - 1, by + SMALL - 1, hot ? GuiStyle.BUTTON_ACTIVE : GuiStyle.BUTTON);
		Component text = Component.translatable(key);
		graphics.text(this.font, text, bx + (SMALL - this.font.width(text)) / 2 + 1, by + 2, GuiStyle.HEADER_TEXT,
				false);
	}

	/** The ghost change a click at {@code (mx, my)} asks for, or -1. */
	private int ghostButtonAt(double mx, double my) {
		if (this.menu.view() != View.PROJECTION) {
			return -1;
		}
		int top = QuarryControllerMenu.BUFFER_Y - 1;
		for (int row = 0; row < 4; row++) {
			int y = top + 2 + row * GHOST_ROW_STEP;
			boolean plus = over(mx, my, PLUS_X, y, SMALL, SMALL);
			boolean minus = row != 0 && row != 3 && over(mx, my, MINUS_X, y, SMALL, SMALL);
			if (!plus && !minus) {
				continue;
			}
			QuarryControllerBlockEntity.ProjectionChange change = switch (row) {
				case 0 -> QuarryControllerBlockEntity.ProjectionChange.TOGGLE;
				case 1 -> plus ? QuarryControllerBlockEntity.ProjectionChange.ALONG_MORE
						: QuarryControllerBlockEntity.ProjectionChange.ALONG_LESS;
				case 2 -> plus ? QuarryControllerBlockEntity.ProjectionChange.ACROSS_MORE
						: QuarryControllerBlockEntity.ProjectionChange.ACROSS_LESS;
				default -> QuarryControllerBlockEntity.ProjectionChange.TURN;
			};
			return QuarryControllerMenu.BUTTON_PROJECTION_BASE + change.ordinal();
		}
		return -1;
	}

	/** The blocks the chosen frame takes, for the ghost view's tooltip, in the tooltip style. */
	private List<Component> materials() {
		List<Component> lines = new ArrayList<>();
		lines.add(TooltipRender.roleLine(TooltipRole.INFO, "gui.alaindustrial.quarry.projection.materials", null));
		Map<QuarryProjection.Part, Integer> counts = QuarryProjection.materials(this.menu.projectionAlong(),
				this.menu.projectionAcross());
		for (Map.Entry<QuarryProjection.Part, Integer> entry : counts.entrySet()) {
			lines.add(TooltipRender.roleLine(TooltipRole.MODULE, "gui.alaindustrial.quarry.projection.material",
					null, Component.translatable(partKey(entry.getKey())), entry.getValue()));
		}
		lines.add(TooltipRender.roleLine(TooltipRole.NOTE, "gui.alaindustrial.quarry.projection.hint", null));
		return lines;
	}

	private static String partKey(QuarryProjection.Part part) {
		return switch (part) {
			case FOUNDATION -> "block.alaindustrial.quarry_foundation";
			case SCAFFOLD -> "block.alaindustrial.tempered_iron_scaffold";
			case HEAD -> "block.alaindustrial.quarry_head";
			case CONTROLLER -> "block.alaindustrial.quarry_controller";
			case RAIL -> "block.alaindustrial.concrete_rail_beam";
			case BRIDGE -> "block.alaindustrial.quarry_bridge_beam";
			case CART -> "block.alaindustrial.quarry_cart";
		};
	}

	/** The filter cell under the cursor, or -1; only while the filter is shown. */
	private int filterCellAt(double mx, double my) {
		if (!this.menu.filterView()) {
			return -1;
		}
		for (int i = 0; i < 9; i++) {
			if (over(mx, my, QuarryControllerMenu.BUFFER_X + i * 18 - 1, QuarryControllerMenu.FILTER_Y - 1, 18, 18)) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * What the work block tells on hover, in the tooltip style ({@code docs/standards/tooltip-style.md}): the pit and
	 * its tier, where the drill digs, what is left and how long, the bit's wear, the experience kept.
	 */
	private List<Component> infoTooltip() {
		List<Component> lines = new ArrayList<>();
		if (this.menu.spanX() > 0) {
			lines.add(TooltipRender.roleLine(TooltipRole.INFO, "gui.alaindustrial.quarry.info.size", null,
					this.menu.spanX(), this.menu.spanZ()));
			lines.add(TooltipRender.roleLine(TooltipRole.TIER, "gui.alaindustrial.quarry.info.tier", null,
					this.menu.tier()));
			lines.add(TooltipRender.roleLine(TooltipRole.RANGE, "gui.alaindustrial.quarry.info.height", null,
					this.menu.layerY()));
			lines.add(TooltipRender.roleLine(TooltipRole.INFO, "gui.alaindustrial.quarry.info.cells_left", null,
					this.menu.cellsLeft()));
			if (this.menu.minutesLeft() > 0) {
				lines.add(TooltipRender.roleLine(TooltipRole.TIME, "gui.alaindustrial.quarry.info.minutes_left", null,
						this.menu.minutesLeft()));
			}
		}
		ItemStack bit = this.menu.getSlot(QuarryControllerBlockEntity.BIT_SLOT).getItem();
		if (!bit.isEmpty() && bit.isDamageableItem()) {
			lines.add(TooltipRender.roleLine(TooltipRole.MODULE, "gui.alaindustrial.quarry.info.bit", null,
					bit.getMaxDamage() - bit.getDamageValue(), bit.getMaxDamage()));
		}
		lines.add(TooltipRender.roleLine(TooltipRole.INFO, "gui.alaindustrial.quarry.info.experience", null,
				this.menu.experience()));
		lines.add(TooltipRender.roleLine(TooltipRole.NOTE, "gui.alaindustrial.quarry.info.pipes", null));
		return lines;
	}

	private boolean overButton(double mx, double my) {
		return over(mx, my, BUTTON_X, BUTTON_Y, BUTTON_SIZE, BUTTON_SIZE);
	}

	private boolean over(double mx, double my, int x, int y, int w, int h) {
		int left = this.leftPos + x;
		int top = this.topPos + y;
		return mx >= left && mx < left + w && my >= top && my < top + h;
	}

	private static ItemStack modeIcon(RedstoneMode mode) {
		return new ItemStack(switch (mode) {
			case IGNORE -> Items.GUNPOWDER;
			case WITH_SIGNAL -> Items.REDSTONE_TORCH;
			case WITHOUT_SIGNAL -> Items.LEVER;
		});
	}

	/** The widest a tooltip line runs before it wraps: the water hint ran across the screen (owner, 2026-12-01). */
	private static final int TOOLTIP_WIDTH = 200;

	@Override
	protected void controlTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		List<Component> lines = null;
		if (overButton(mouseX, mouseY)) {
			lines = List.of(Component.translatable("gui.alaindustrial.block_breaker.redstone."
					+ this.menu.redstoneMode().name().toLowerCase(Locale.ROOT)));
		} else if (over(mouseX, mouseY, HEAT_X, GAUGE_LABEL_Y, GAUGE_W, GAUGE_BAR_Y + GAUGE_BAR_H - GAUGE_LABEL_Y)) {
			lines = List.of(TooltipRender.roleLine(TooltipRole.WARNING, "gui.alaindustrial.quarry.gauge.heat_tip",
					null));
		} else if (over(mouseX, mouseY, WATER_X, GAUGE_LABEL_Y, GAUGE_W, GAUGE_BAR_Y + GAUGE_BAR_H - GAUGE_LABEL_Y)) {
			lines = List.of(TooltipRender.roleLine(TooltipRole.FLUID, "gui.alaindustrial.quarry.water_mb", null,
					this.menu.waterMb(), this.menu.waterPermille() / 10),
					TooltipRender.roleLine(TooltipRole.NOTE, "gui.alaindustrial.quarry.gauge.water_tip", null));
		} else if (overFilterButton(mouseX, mouseY)) {
			lines = List.of(Component.translatable(this.menu.view() == View.FILTER
					? "gui.alaindustrial.quarry.filter.hide" : "gui.alaindustrial.quarry.filter.show"));
		} else if (overGhostButton(mouseX, mouseY)) {
			lines = List.of(Component.translatable(this.menu.view() == View.PROJECTION
					? "gui.alaindustrial.quarry.filter.hide" : "gui.alaindustrial.quarry.projection.show"));
		} else if (overXpButton(mouseX, mouseY)) {
			lines = List.of(Component.translatable("gui.alaindustrial.quarry.experience.take",
					TooltipUnits.grouped(this.menu.experience())));
		} else if (this.menu.view() == View.PROJECTION && over(mouseX, mouseY, QuarryControllerMenu.BUFFER_X - 1,
				QuarryControllerMenu.BUFFER_Y - 1, MINUS_X - QuarryControllerMenu.BUFFER_X - 1, 54)) {
			lines = materials();
		} else if (over(mouseX, mouseY, INFO_X, LAYER_Y, INFO_RIGHT - INFO_X, CYCLE_Y + 10 - LAYER_Y)) {
			lines = infoTooltip();
		}
		if (lines != null) {
			List<FormattedCharSequence> shown = new ArrayList<>();
			for (Component line : lines) {
				shown.addAll(this.font.split(line, TOOLTIP_WIDTH));
			}
			graphics.setTooltipForNextFrame(this.font, shown, mouseX, mouseY);
		}
	}

	@Override
	protected boolean controlClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || this.minecraft == null
				|| this.minecraft.gameMode == null) {
			return super.controlClicked(event, doubleClick);
		}
		if (overButton(event.x(), event.y())) {
			press(QuarryControllerMenu.BUTTON_REDSTONE_MODE);
			return true;
		}
		if (overXpButton(event.x(), event.y())) {
			if (this.menu.experience() > 0) {
				press(QuarryControllerMenu.BUTTON_TAKE_EXPERIENCE);
			}
			return true;
		}
		if (overFilterButton(event.x(), event.y())) {
			switchView(View.FILTER);
			return true;
		}
		if (overGhostButton(event.x(), event.y())) {
			switchView(View.PROJECTION);
			return true;
		}
		int ghost = ghostButtonAt(event.x(), event.y());
		if (ghost >= 0) {
			press(ghost);
			return true;
		}
		int cell = filterCellAt(event.x(), event.y());
		if (cell >= 0) {
			// The server reads the item off the cursor itself; an empty cursor clears the cell.
			this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId,
					QuarryControllerMenu.BUTTON_FILTER_BASE + cell);
			return true;
		}
		return super.controlClicked(event, doubleClick);
	}

	/** Shows {@code view} in the buffer's place, or the buffer again when it is already shown. */
	private void switchView(View view) {
		this.menu.setView(this.menu.view() == view ? View.BUFFER : view);
		this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	private void press(int button) {
		this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, button);
		this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	@Override
	public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractContents(graphics, mouseX, mouseY, partialTick);
		Component reason = blockingReason();
		if (reason != null) {
			drawFittedStatus(graphics, reason, STATUS_BAND.y(), STATUS_BAND.left(), STATUS_BAND.right(),
					GuiStyle.STATUS_BLOCKING);
		}
	}

	/** Why the quarry stands, or null while it works or is done: the frame's broken rule while it is not formed. */
	private Component blockingReason() {
		QuarryWorkStatus status = this.menu.workStatus();
		if (!status.isBlocking()) {
			return null;
		}
		QuarryFrameScan.Status frame = this.menu.frameStatus();
		if (status == QuarryWorkStatus.NOT_FORMED && frame != QuarryFrameScan.Status.FORMED) {
			Component rule = Component.translatable(frameKey(frame));
			return hasPlace(frame) ? Component.translatable("gui.alaindustrial.quarry.frame.at", rule,
					this.menu.problemX(), this.menu.problemY(), this.menu.problemZ()) : rule;
		}
		return Component.translatable(status.translationKey());
	}

	/** Whether the frame's broken rule points at one block (the rest are about the frame as a whole). */
	private static boolean hasPlace(QuarryFrameScan.Status frame) {
		return switch (frame) {
			case UNSCANNED, FORMED, TOO_SMALL, TOO_LARGE, NO_BRIDGE, CONTROLLER_NOT_ON_EDGE -> false;
			default -> true;
		};
	}

	/** The short caption of a frame status, without the coordinates the chat message carries. */
	public static String frameKey(QuarryFrameScan.Status frame) {
		return "gui.alaindustrial.quarry.frame." + frame.name().toLowerCase(Locale.ROOT);
	}
}
