package dev.alaindustrial.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.alaindustrial.Industrialization;
import dev.alaindustrial.block.entity.CreativeEnergySinkBlockEntity;
import dev.alaindustrial.client.ReadoutFormat;
import dev.alaindustrial.client.ServerBalance;
import dev.alaindustrial.menu.CreativeEnergySinkMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Creative Energy Sink (MOD-1016): the limit's switch, presets and slider in the creative source's
 * layout, and under them what the block takes in — now, on average, in total — with a reset of the total.
 *
 * <p>The slider sends on release only, and the asked-for limit is shown until the server confirms it, both for the
 * reasons {@link CreativeEnergySourceScreen} gives. A drag snaps to {@link #DRAG_STEP} EU, since a pixel is worth
 * about 55; the wheel moves one EU, so every number of the scale can be set.
 */
public class CreativeEnergySinkScreen extends MachineScreen<CreativeEnergySinkMenu> {

	private static final Identifier TEXTURE =
			Industrialization.id("textures/gui/container/creative_energy_sink.png");
	private static final String KEY = "gui.alaindustrial.creative_energy_sink.";

	/** The limit's switch, across the content width. */
	private static final int TOGGLE_X = 8, TOGGLE_Y = 18, TOGGLE_W = 160, TOGGLE_H = 16;
	/** Preset row: three equal buttons. */
	private static final int PRESET_Y = 37, PRESET_W = 50, PRESET_H = 16;
	private static final int[] PRESET_X = {8, 63, 118};
	private static final int LIMIT_TEXT_Y = 57;
	/** The slider's well (what the mouse hits) and the track one pixel inside it; both baked in the atlas. */
	private static final int SLIDER_X = 8, SLIDER_Y = 68, SLIDER_W = 160, SLIDER_H = 14;
	private static final int TRACK_X = 9, TRACK_Y = 69, TRACK_W = 158, TRACK_H = 12;
	private static final int THUMB_W = 10;
	private static final int TRAVEL = TRACK_W - THUMB_W;
	/** The readout card baked in the atlas, its three rows and the reset button in the last of them. */
	private static final int ROW_LEFT = 12, ROW_RIGHT = 164, ROW_Y = 90, ROW_H = 11;
	private static final int RESET_X = 154, RESET_Y = 110, RESET_W = 12, RESET_H = 12;
	/** Smallest space between a row's label and its value. */
	private static final int ROW_GAP = 4;

	/** EU per tick a drag snaps to. */
	private static final int DRAG_STEP = 32;

	private static final int BUTTON_BG = 0xFF5A5A64;
	private static final int BUTTON_BG_ACTIVE = 0xFF1C7F96;
	private static final int BUTTON_EDGE_HI = 0xFF9A9AA6;
	private static final int BUTTON_EDGE_LO = 0xFF2A2A30;
	private static final int BUTTON_EDGE_ACTIVE = 0xFF9BEFFF;
	private static final int THUMB_LO = 0xFF0C4654;

	/** The limit asked for and not confirmed yet, or -1 when the menu is the only source. */
	private int pendingLimit = -1;
	private int pendingTicks;
	/** True while the mouse button is held on the slider; nothing is sent meanwhile. */
	private boolean dragging;
	private int dragTicks;

	/** How long a request may stay unconfirmed, and a drag without its release, before the screen drops it. */
	private static final int PENDING_TIMEOUT_TICKS = 40;
	private static final int DRAG_WATCHDOG_TICKS = 600;

	public CreativeEnergySinkScreen(CreativeEnergySinkMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, 176, CreativeEnergySinkMenu.IMAGE_HEIGHT);
	}

	@Override
	protected Identifier texture() {
		return TEXTURE;
	}

	/** No upgrade panel, so no statistics chip and no tab; the window is the block's own statistics. */
	@Override
	protected boolean hasStatsTab() {
		return false;
	}

	@Override
	protected OverlayModality overlayModality() {
		return OverlayModality.ANY_PANEL_OPEN;
	}

	private int displayedLimit() {
		return pendingLimit >= 0 ? pendingLimit : this.menu.getLimit();
	}

	/** Whether the limit is on; a limit just asked for switches it on. */
	private boolean displayedLimited() {
		return pendingLimit >= 0 || this.menu.isLimited();
	}

	@Override
	protected void drawMachineFrame(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		blitStaticFrame(graphics);
		int offset = TRAVEL * displayedLimit() / CreativeEnergySinkBlockEntity.MAX_LIMIT;
		boolean on = displayedLimited();
		bevel(graphics, TRACK_X + offset, TRACK_Y, THUMB_W, TRACK_H, on ? BUTTON_BG_ACTIVE : BUTTON_BG,
				on ? BUTTON_EDGE_ACTIVE : BUTTON_EDGE_HI, on ? THUMB_LO : BUTTON_EDGE_LO);
	}

	@Override
	protected void drawUnderPanels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		boolean on = displayedLimited();
		int limit = displayedLimit();
		button(graphics, TOGGLE_X, TOGGLE_Y, TOGGLE_W, TOGGLE_H, on, mouseX, mouseY,
				Component.translatable(KEY + (on ? "limit.on" : "limit.off")));
		for (int i = 0; i < PRESET_X.length; i++) {
			button(graphics, PRESET_X[i], PRESET_Y, PRESET_W, PRESET_H, on && limit == presetValue(i), mouseX, mouseY,
					Component.translatable(presetKey(i)));
		}
		drawFittedStatus(graphics, on
				? Component.translatable(KEY + "limit.value", ReadoutFormat.exact(limit))
				: Component.translatable(KEY + "limit.none"),
				LIMIT_TEXT_Y, SLIDER_X, SLIDER_X + SLIDER_W, GuiStyle.TEXT);

		row(graphics, 0, "current", "rate", this.menu.getCurrentIntake(), ROW_RIGHT);
		row(graphics, 1, "average", "rate", this.menu.getAverageIntake(), ROW_RIGHT);
		row(graphics, 2, "total", "amount", this.menu.getTotalIntake(), RESET_X - ROW_GAP);
		if (over(mouseX, mouseY, RESET_X, RESET_Y, RESET_W, RESET_H)) {
			int x = this.leftPos + RESET_X;
			int y = this.topPos + RESET_Y;
			graphics.fill(x, y, x + RESET_W, y + RESET_H, GuiStyle.HOVER_WASH);
		}
	}

	/**
	 * One readout: its label at the left, its value at the right edge. A value too long for the row is abbreviated
	 * (the tooltip has it in full); a label too long for what is left shrinks.
	 */
	private void row(GuiGraphicsExtractor graphics, int index, String label, String unit, long value, int right) {
		Component name = Component.translatable(KEY + label);
		Component shown = Component.translatable(KEY + unit, ReadoutFormat.exact(value));
		int width = right - ROW_LEFT;
		if (this.font.width(name) + ROW_GAP + this.font.width(shown) > width) {
			shown = Component.translatable(KEY + unit, ReadoutFormat.compact(value));
		}
		int y = this.topPos + ROW_Y + index * ROW_H;
		int valueWidth = this.font.width(shown);
		graphics.text(this.font, shown, this.leftPos + right - valueWidth, y, GuiStyle.TEXT, false);

		int room = width - ROW_GAP - valueWidth;
		float scale = Math.min(1.0F, Math.max(MIN_STATUS_SCALE, (float) room / this.font.width(name)));
		graphics.pose().pushMatrix();
		graphics.pose().translate(this.leftPos + ROW_LEFT, y);
		graphics.pose().scale(scale, scale);
		graphics.text(this.font, name, 0, 0, GuiStyle.TEXT, false);
		graphics.pose().popMatrix();
	}

	private void button(GuiGraphicsExtractor graphics, int rx, int ry, int w, int h, boolean active,
			int mouseX, int mouseY, Component label) {
		bevel(graphics, rx, ry, w, h, active ? BUTTON_BG_ACTIVE : BUTTON_BG,
				active ? BUTTON_EDGE_ACTIVE : BUTTON_EDGE_HI, BUTTON_EDGE_LO);
		if (over(mouseX, mouseY, rx, ry, w, h)) {
			int x = this.leftPos + rx;
			int y = this.topPos + ry;
			graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, GuiStyle.HOVER_WASH);
		}
		drawFittedStatus(graphics, label, ry + (h - 8) / 2, rx + 3, rx + w - 3, GuiStyle.CHIP_TEXT);
	}

	/** A raised plate: a light edge at the top left, a dark one at the bottom right. */
	private void bevel(GuiGraphicsExtractor graphics, int rx, int ry, int w, int h, int face, int light, int dark) {
		int x = this.leftPos + rx;
		int y = this.topPos + ry;
		graphics.fill(x, y, x + w, y + h, face);
		graphics.fill(x, y, x + w, y + 1, light);
		graphics.fill(x, y, x + 1, y + h, light);
		graphics.fill(x, y + h - 1, x + w, y + h, dark);
		graphics.fill(x + w - 1, y, x + w, y + h, dark);
	}

	private static int presetValue(int index) {
		return switch (index) {
			case 0 -> ServerBalance.tierLvVoltage();
			case 1 -> ServerBalance.tierMvVoltage();
			default -> ServerBalance.tierHvVoltage();
		};
	}

	/** The tier names are the creative source's: the same three presets. */
	private static String presetKey(int index) {
		return switch (index) {
			case 0 -> "gui.alaindustrial.creative_energy_source.preset.lv";
			case 1 -> "gui.alaindustrial.creative_energy_source.preset.mv";
			default -> "gui.alaindustrial.creative_energy_source.preset.hv";
		};
	}

	// --- input ---------------------------------------------------------------------------------

	@Override
	protected void containerTick() {
		super.containerTick();
		if (dragging) {
			if (--dragTicks <= 0) {
				dragging = false;
				pendingLimit = -1;
			}
			return;
		}
		if (pendingLimit >= 0
				&& (this.menu.isLimited() && this.menu.getLimit() == pendingLimit || --pendingTicks <= 0)) {
			pendingLimit = -1;
		}
	}

	private void request(int limit, int buttonId) {
		pendingLimit = CreativeEnergySinkBlockEntity.clampLimit(limit);
		pendingTicks = PENDING_TIMEOUT_TICKS;
		send(buttonId);
	}

	private void requestLimit(int limit) {
		int clamped = CreativeEnergySinkBlockEntity.clampLimit(limit);
		request(clamped, CreativeEnergySinkMenu.LIMIT_BASE + clamped);
	}

	private void send(int buttonId) {
		if (this.minecraft != null && this.minecraft.gameMode != null) {
			this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
		}
	}

	private boolean over(double mx, double my, int rx, int ry, int w, int h) {
		return mx >= this.leftPos + rx && mx < this.leftPos + rx + w
				&& my >= this.topPos + ry && my < this.topPos + ry + h;
	}

	private boolean overSlider(double mx, double my) {
		return over(mx, my, SLIDER_X, SLIDER_Y, SLIDER_W, SLIDER_H);
	}

	/** The limit under the mouse, snapped to {@link #DRAG_STEP}. */
	private int limitAtMouse(double mouseX) {
		double local = mouseX - this.leftPos - TRACK_X - THUMB_W / 2.0;
		double steps = local * CreativeEnergySinkBlockEntity.MAX_LIMIT / TRAVEL / DRAG_STEP;
		return CreativeEnergySinkBlockEntity.clampLimit((int) Math.round(steps) * DRAG_STEP);
	}

	@Override
	protected boolean controlClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}
		double x = event.x();
		double y = event.y();
		if (over(x, y, TOGGLE_X, TOGGLE_Y, TOGGLE_W, TOGGLE_H)) {
			pendingLimit = -1;
			send(CreativeEnergySinkMenu.BUTTON_TOGGLE);
			return true;
		}
		if (over(x, y, RESET_X, RESET_Y, RESET_W, RESET_H)) {
			send(CreativeEnergySinkMenu.BUTTON_RESET);
			return true;
		}
		for (int i = 0; i < PRESET_X.length; i++) {
			if (over(x, y, PRESET_X[i], PRESET_Y, PRESET_W, PRESET_H)) {
				// A preset sends its own id: the server knows its tier voltages better than this screen does.
				request(presetValue(i), CreativeEnergySinkMenu.BUTTON_PRESET_LV + i);
				return true;
			}
		}
		if (overSlider(x, y)) {
			dragging = true;
			dragTicks = DRAG_WATCHDOG_TICKS;
			pendingLimit = limitAtMouse(x);
			return true;
		}
		return false;
	}

	@Override
	protected boolean controlDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (dragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			pendingLimit = limitAtMouse(event.x());
			dragTicks = DRAG_WATCHDOG_TICKS;
			return true;
		}
		return false;
	}

	@Override
	protected boolean controlReleased(MouseButtonEvent event) {
		if (dragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			dragging = false;
			requestLimit(displayedLimit());
			return true;
		}
		return false;
	}

	@Override
	protected boolean controlScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY != 0 && !dragging && overSlider(mouseX, mouseY)) {
			requestLimit(displayedLimit() + (int) Math.signum(scrollY));
			return true;
		}
		return false;
	}

	@Override
	protected void controlTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (overSlider(mouseX, mouseY)) {
			sentenceTooltip(graphics, Component.translatable(KEY + "slider.tip"), mouseX, mouseY);
		} else if (over(mouseX, mouseY, TOGGLE_X, TOGGLE_Y, TOGGLE_W, TOGGLE_H)
				|| over(mouseX, mouseY, SLIDER_X, LIMIT_TEXT_Y, SLIDER_W, this.font.lineHeight)) {
			sentenceTooltip(graphics, Component.translatable(KEY + "limit.tip"), mouseX, mouseY);
		} else if (over(mouseX, mouseY, RESET_X, RESET_Y, RESET_W, RESET_H)) {
			sentenceTooltip(graphics, Component.translatable(KEY + "reset.tip"), mouseX, mouseY);
		} else {
			long[] values = {this.menu.getCurrentIntake(), this.menu.getAverageIntake(), this.menu.getTotalIntake()};
			for (int i = 0; i < values.length; i++) {
				if (over(mouseX, mouseY, ROW_LEFT, ROW_Y + i * ROW_H, ROW_RIGHT - ROW_LEFT, ROW_H)) {
					sentenceTooltip(graphics, Component.translatable(KEY + (i == 2 ? "amount" : "rate"),
							ReadoutFormat.exact(values[i])), mouseX, mouseY);
				}
			}
		}
	}
}
