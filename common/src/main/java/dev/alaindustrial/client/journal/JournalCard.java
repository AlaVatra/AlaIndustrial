package dev.alaindustrial.client.journal;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.client.dashboard.DashboardScreen;
import dev.alaindustrial.client.screen.GuiStyle;
import dev.alaindustrial.journal.JournalItem;
import dev.alaindustrial.journal.JournalRole;
import dev.alaindustrial.journal.JournalState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The card of one item of the journal (MOD-1050): what to do, why, where to get the rare part, the ways that count, and
 * the way to the guide book and the blueprint (MOD-1051). A card taller than its frame scrolls with the wheel.
 */
public final class JournalCard {

	private static final Identifier TICK = Identifier.withDefaultNamespace("container/beacon/confirm");
	private static final int TICK_SIZE = 10;
	private static final int PAD = 5;
	private static final int BUTTON_H = 16;
	private static final int FIELD_GAP = 3;
	private static final int FIELD_LINES = 3;
	private static final int WAY_INDENT = 12;
	private static final int SCROLLBAR_W = 2;
	private static final int SCROLL_STEP = 9;

	/** One text of the card; {@code way} names the advancement whose tick stands before it, or null. */
	private record Row(JournalText text, int colour, @Nullable String way) {
	}

	private final List<Row> rows = new ArrayList<>();
	private Font font;
	private Button guide;
	private Button blueprint;
	private @Nullable JournalItem item;
	private int left, top, right, bottom;
	private int scroll;

	/** Marks something as done, 10×10. */
	public static void tick(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, TICK, x, y, TICK_SIZE, TICK_SIZE, GuiStyle.STATUS_GOOD_TICK);
	}

	/** (Re)creates the two buttons on the screen that holds the card. */
	public void init(DashboardScreen screen) {
		font = screen.getFont();
		guide = screen.addPageWidget(Button.builder(Component.translatable("gui.alaindustrial.journal.guide"),
				b -> JournalLinks.openGuide(item, screen)).size(0, BUTTON_H).build());
		blueprint = screen.addPageWidget(Button.builder(Component.translatable("blueprint.alaindustrial.guide_button"),
				b -> JournalLinks.openBlueprint(item, screen)).size(0, BUTTON_H).build());
	}

	/** Lays the card of {@code shown} out in the given frame. */
	public void show(@Nullable JournalItem shown, int left, int top, int right, int bottom) {
		this.item = shown;
		this.left = left;
		this.top = top;
		this.right = right;
		this.bottom = bottom;
		scroll = 0;
		rows.clear();
		if (shown == null) {
			return;
		}
		add(shown.doKey(), GuiStyle.TEXT);
		add(shown.whyKey(), GuiStyle.TEXT_DIM);
		if (shown.hasWhere()) {
			add(shown.whereKey(), GuiStyle.CARD_OPEN_EDGE);
		}
		if (shown.advancements().size() > 1) {
			add("gui.alaindustrial.journal.any_of", GuiStyle.TEXT);
			for (String way : shown.advancements()) {
				rows.add(new Row(JournalText.fit(font, Component.translatable(
						"advancements.alaindustrial." + way + ".description"), textWidth() - WAY_INDENT, 2),
						GuiStyle.TEXT_DIM, way));
			}
		}
		int half = (right - left - 2 * PAD - 4) / 2;
		int y = bottom - PAD - BUTTON_H;
		boolean both = JournalLinks.hasBlueprint(shown);
		guide.setRectangle(both ? half : 2 * half + 4, BUTTON_H, left + PAD, y);
		blueprint.setRectangle(half, BUTTON_H, left + PAD + half + 4, y);
	}

	private void add(String key, int colour) {
		rows.add(new Row(JournalText.fit(font, Component.translatable(key), textWidth(), FIELD_LINES), colour, null));
	}

	private int textWidth() {
		return right - left - 2 * PAD - SCROLLBAR_W - 2;
	}

	/** Shows or hides the buttons with the page. */
	public void setShown(boolean shown) {
		if (guide != null) {
			guide.visible = shown;
			blueprint.visible = shown && item != null && JournalLinks.hasBlueprint(item);
		}
	}

	private int textTop() {
		return top + PAD + 13;
	}

	private int textBottom() {
		return bottom - PAD - BUTTON_H - 3;
	}

	private int contentHeight() {
		return rows.stream().mapToInt(row -> row.text().height() + FIELD_GAP).sum() - FIELD_GAP;
	}

	private int maxScroll() {
		return Math.max(0, contentHeight() - (textBottom() - textTop()));
	}

	/** A wheel turn; returns whether the card took it. */
	public boolean scroll(double mouseX, double mouseY, double amount) {
		if (maxScroll() == 0 || mouseX < left || mouseX >= right || mouseY < top || mouseY >= bottom) {
			return false;
		}
		scroll = Math.clamp(scroll - Math.round(amount * SCROLL_STEP), 0, maxScroll());
		return true;
	}

	/** Draws the card; only with an item shown. */
	public void draw(GuiGraphicsExtractor g, JournalState state) {
		g.fill(left, top, right, bottom, GuiStyle.CARD);
		g.outline(left, top, right - left, bottom - top, GuiStyle.CARD_OPEN_EDGE);
		boolean done = state.isClosed(item);
		int titleRight = right - PAD;
		Component tag = done ? Component.translatable("gui.alaindustrial.journal.done") : roleTag(item.role());
		if (tag != null) {
			JournalText text = JournalText.fit(font, tag, (right - left) / 3, 1);
			titleRight -= Math.round(font.width(tag) * text.scale());
			text.draw(g, font, titleRight, top + PAD, done ? GuiStyle.STATUS_GOOD : GuiStyle.TEXT_DIM);
			titleRight -= 6;
		}
		JournalText.fit(font, Component.translatable(item.titleKey()), titleRight - left - PAD, 1)
				.draw(g, font, left + PAD, top + PAD, GuiStyle.CARD_OPEN_EDGE);

		g.enableScissor(left + 1, textTop() - 1, right - 1, textBottom());
		int y = textTop() - scroll;
		for (Row row : rows) {
			int indent = row.way() == null ? 0 : WAY_INDENT;
			row.text().draw(g, font, left + PAD + indent, y, row.colour());
			if (row.way() != null) {
				if (done && earned(row.way())) {
					tick(g, left + PAD, y - 1);
				} else {
					g.outline(left + PAD + 3, y + 2, 4, 4, GuiStyle.TEXT_DIM);
				}
			}
			y += row.text().height() + FIELD_GAP;
		}
		g.disableScissor();
		drawScrollbar(g);
	}

	private void drawScrollbar(GuiGraphicsExtractor g) {
		if (maxScroll() == 0) {
			return;
		}
		int area = textBottom() - textTop();
		int thumb = Math.max(8, area * area / contentHeight());
		int thumbTop = textTop() + (area - thumb) * scroll / maxScroll();
		int x = right - PAD - SCROLLBAR_W + 2;
		g.fill(x, textTop(), x + SCROLLBAR_W, textTop() + area, GuiStyle.SLOT);
		g.fill(x, thumbTop, x + SCROLLBAR_W, thumbTop + thumb, GuiStyle.TEXT);
	}

	private static @Nullable Component roleTag(JournalRole role) {
		return switch (role) {
			case MILESTONE -> Component.translatable("gui.alaindustrial.journal.milestone");
			case OPTIONAL -> Component.translatable("gui.alaindustrial.journal.optional");
			case STEP -> null;
		};
	}

	/** Whether the player has this advancement of the mod, as far as the client has been told. */
	private static boolean earned(String way) {
		if (Minecraft.getInstance().getConnection() == null) {
			return false;
		}
		ClientAdvancements known = Minecraft.getInstance().getConnection().getAdvancements();
		AdvancementHolder holder = known.get(Industrialization.id(way));
		AdvancementProgress progress = holder == null ? null : known.progress().get(holder);
		return progress != null && progress.isDone();
	}
}
