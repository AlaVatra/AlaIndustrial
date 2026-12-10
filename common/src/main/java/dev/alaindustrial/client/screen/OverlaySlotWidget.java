package dev.alaindustrial.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.world.inventory.Slot;

/**
 * A slot as a widget, the form every container slot takes since Minecraft 26.4 (MOD-1059), for a screen whose own
 * tooltips come before the slot's.
 *
 * <p>Two things the vanilla widget would do differently from our screens before 26.4. A slot under a point the screen
 * calls covered (an open overlay's footprint on a machine screen) is not hovered: no highlight, no tooltip, no click —
 * the {@code isHovering} rule vanilla no longer asks for slots. And the slot's tooltip is not set while the slot is
 * drawn but when the screen asks for it through {@link #extractTooltips}, at the place its tooltip order had the
 * vanilla slot tooltip (MOD-762). Within one frame the first tooltip set is the one shown.
 */
final class OverlaySlotWidget extends SlotWidget {

	/** For a screen with nothing drawn over its slots. */
	static final BiPredicate<Double, Double> NEVER_COVERED = (x, y) -> false;

	private final BiPredicate<Double, Double> covered;

	private OverlaySlotWidget(Slot slot, Minecraft minecraft, int containerWidth, int leftPos, int topPos,
			BiPredicate<Double, Double> covered) {
		super(slot, minecraft, containerWidth, leftPos, topPos, SlotWidget.defaultTooltip(minecraft));
		this.covered = covered;
	}

	/** One widget for each of {@code slots} that {@code keep} accepts, in menu order. */
	static List<OverlaySlotWidget> build(List<Slot> slots, Predicate<Slot> keep, Minecraft minecraft,
			int containerWidth, int leftPos, int topPos, BiPredicate<Double, Double> covered) {
		List<OverlaySlotWidget> widgets = new ArrayList<>(slots.size());
		for (Slot slot : slots) {
			if (keep.test(slot)) {
				widgets.add(new OverlaySlotWidget(slot, minecraft, containerWidth, leftPos, topPos, covered));
			}
		}
		return List.copyOf(widgets);
	}

	/** The vanilla slot tooltip of whichever widget is hovered, or focused from the keyboard. */
	static void extractTooltips(List<OverlaySlotWidget> widgets, GuiGraphicsExtractor graphics) {
		for (OverlaySlotWidget widget : widgets) {
			widget.extractDeferredTooltip(graphics);
		}
	}

	/** Hover and click both read this rectangle test, so a covered slot is neither lit nor clickable. */
	@Override
	protected boolean areCoordinatesInRectangle(double x, double y) {
		return super.areCoordinatesInRectangle(x, y) && !covered.test(x, y);
	}

	/** Deferred to {@link #extractTooltips}: the screen decides when in the frame a slot may claim the tooltip. */
	@Override
	protected void extractTooltipForNextRenderPass(GuiGraphicsExtractor graphics) {
	}

	private void extractDeferredTooltip(GuiGraphicsExtractor graphics) {
		super.extractTooltipForNextRenderPass(graphics);
	}
}
