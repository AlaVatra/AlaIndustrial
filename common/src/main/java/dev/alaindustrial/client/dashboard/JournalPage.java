package dev.alaindustrial.client.dashboard;

import dev.alaindustrial.client.journal.JournalCard;
import dev.alaindustrial.client.journal.JournalLines;
import dev.alaindustrial.client.journal.JournalText;
import dev.alaindustrial.client.screen.GuiStyle;
import dev.alaindustrial.client.screen.tabs.TabPage;
import dev.alaindustrial.journal.JournalChapter;
import dev.alaindustrial.journal.JournalClientCache;
import dev.alaindustrial.journal.JournalItem;
import dev.alaindustrial.journal.JournalManifest;
import dev.alaindustrial.journal.JournalRole;
import dev.alaindustrial.journal.JournalRules;
import dev.alaindustrial.journal.JournalRules.Visibility;
import dev.alaindustrial.journal.JournalState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The profile's «Journal» tab (MOD-1050): the chapters down the left, the chosen one on the right as a trail of items,
 * and under the trail the card of the chosen item. What each chapter shows is {@link JournalRules#visibility}: the
 * chapters reached are whole, the next one is a name and the silhouettes of its milestones, the rest is fog.
 *
 * <p>The choice survives a visit to the guide book or a blueprint: both come back to the same screen object.
 */
public final class JournalPage implements TabPage {

	private static final List<JournalChapter> CHAPTERS = JournalManifest.CHAPTERS;
	private static final int PAD = 8;
	private static final int GAP = 3;
	private static final int ROW_MAX_H = 36;
	private static final int LIST_MIN_W = 76;
	private static final int LIST_MAX_W = 104;
	private static final int GOAL_LINES = 2;
	private static final int GOAL_TOP = 12;
	private static final int TRAIL_TOP = GOAL_TOP + 9 * GOAL_LINES + 3;
	private static final int STEP_SIZE = 20;
	private static final int MILESTONE_SIZE = 26;
	private static final int MAX_LINK = 14;
	/** The frame of the chosen item stands this far outside its square. */
	private static final int FRAME = 2;
	private static final int CARD_TOP = TRAIL_TOP + MILESTONE_SIZE + 5;
	private static final String FOG = "???";
	/** Laid over a milestone of the next chapter: its shape stays, its picture does not. */
	private static final int SILHOUETTE_WASH = 0xD0373737;

	/** One item of the trail and the square it is drawn in. */
	private record Node(JournalItem item, int x, int y, int size) {
		private boolean contains(double mouseX, double mouseY) {
			return mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
		}
	}

	private final DashboardScreen screen;
	private final JournalCard card = new JournalCard();
	private JournalChapter chapter;
	private @Nullable JournalItem item;
	private boolean shown;
	private int left, top, right, bottom, listW, rowH;

	JournalPage(DashboardScreen screen) {
		this.screen = screen;
		showNextStep();
	}

	/** Turns to the open chapter and its nearest milestone; with all chapters closed, to the last one. */
	void showNextStep() {
		JournalChapter open = JournalRules.openChapter(CHAPTERS, JournalClientCache.current());
		showChapter(open == null ? CHAPTERS.getLast() : open);
	}

	/** Turns to a chapter, as a click on its row does; one still in the fog stays there. */
	public void showChapter(JournalChapter wanted) {
		if (visibility(wanted) == Visibility.HIDDEN) {
			return;
		}
		chapter = wanted;
		item = null;
		settleItem();
		layOutCard();
	}

	/** Opens the card of an item of the chapter shown, as a click on it does. */
	public void showItem(JournalItem wanted) {
		if (visibility(chapter) == Visibility.OPEN && chapter.items().contains(wanted)) {
			item = wanted;
			layOutCard();
		}
	}

	/** The chapter shown. */
	public JournalChapter chapter() {
		return chapter;
	}

	/** The item whose card is open; null while the chapter shown is the next one. */
	public @Nullable JournalItem item() {
		return item;
	}

	/** The middle of an item on the trail, for a driver that clicks it. */
	public int[] centreOf(JournalItem wanted) {
		return nodes().stream().filter(node -> node.item().equals(wanted))
				.map(node -> new int[] {node.x() + node.size() / 2, node.y() + node.size() / 2})
				.findFirst().orElseThrow();
	}

	/** The middle of a chapter's row, for a driver that clicks it. */
	public int[] centreOf(JournalChapter wanted) {
		return new int[] {left + listW / 2, rowTop(CHAPTERS.indexOf(wanted)) + rowH / 2};
	}

	private static Visibility visibility(JournalChapter chapter) {
		return JournalRules.visibility(CHAPTERS, JournalClientCache.current(), chapter);
	}

	/** A chapter shown whole always has a card open: the nearest milestone, else what is left to do, else the first. */
	private void settleItem() {
		if (item != null || visibility(chapter) != Visibility.OPEN) {
			return;
		}
		JournalState state = JournalClientCache.current();
		JournalItem next = JournalRules.nextStep(CHAPTERS, state);
		item = next != null && chapter.items().contains(next) ? next
				: chapter.items().stream().filter(one -> !state.isClosed(one)).findFirst()
						.orElse(chapter.items().getFirst());
	}

	// --- TabPage ------------------------------------------------------------------------------------

	@Override
	public Component title() {
		return Component.translatable("gui.alaindustrial.journal.tab");
	}

	@Override
	public ItemStack icon() {
		return JournalLines.icon("alaindustrial:guide_book");
	}

	@Override
	public int badgeColour() {
		return 0;
	}

	@Override
	public void init() {
		left = screen.panelX() + PAD;
		top = screen.panelY() + DashboardScreen.HEADER + 6;
		right = screen.panelX() + screen.panelW() - PAD;
		bottom = screen.panelY() + screen.panelH() - PAD;
		listW = Math.clamp((right - left) * 27L / 100, LIST_MIN_W, LIST_MAX_W);
		rowH = Math.min(ROW_MAX_H, (bottom - top + GAP) / CHAPTERS.size() - GAP);
		card.init(screen);
		layOutCard();
	}

	private void layOutCard() {
		if (listW > 0) {
			card.show(item, contentLeft(), top + CARD_TOP, right, bottom);
			card.setShown(shown && item != null);
		}
	}

	@Override
	public void setShown(boolean shown) {
		this.shown = shown;
		card.setShown(shown && item != null);
	}

	/** The next chapter may open while its page is being read. */
	@Override
	public void tick() {
		if (item == null && visibility(chapter) == Visibility.OPEN) {
			settleItem();
			layOutCard();
		}
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		JournalState state = JournalClientCache.current();
		for (int i = 0; i < CHAPTERS.size(); i++) {
			drawRow(g, CHAPTERS.get(i), rowTop(i), state, rowAt(mouseX, mouseY) == i);
		}
		drawChapter(g, state);
		if (item != null) {
			card.draw(g, state);
		}
	}

	@Override
	public boolean tooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int row = rowAt(mouseX, mouseY);
		if (row >= 0) {
			g.setTooltipForNextFrame(visibility(CHAPTERS.get(row)) == Visibility.HIDDEN
					? Component.translatable("gui.alaindustrial.journal.fog")
					: Component.translatable(CHAPTERS.get(row).titleKey()), mouseX, mouseY);
			return true;
		}
		for (Node node : nodes()) {
			if (node.contains(mouseX, mouseY) && visibility(chapter) == Visibility.OPEN) {
				g.setTooltipForNextFrame(Component.translatable(node.item().titleKey()), mouseX, mouseY);
				return true;
			}
		}
		return false;
	}

	@Override
	public void mouseReleased(MouseButtonEvent event) {
		// nothing is dragged here
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event) {
		int row = rowAt(event.x(), event.y());
		if (row >= 0 && visibility(CHAPTERS.get(row)) != Visibility.HIDDEN) {
			showChapter(CHAPTERS.get(row));
			return true;
		}
		for (Node node : nodes()) {
			if (node.contains(event.x(), event.y()) && visibility(chapter) == Visibility.OPEN) {
				showItem(node.item());
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
		return item != null && card.scroll(mouseX, mouseY, scrollY);
	}

	// --- The chapters -------------------------------------------------------------------------------

	private int rowTop(int index) {
		return top + index * (rowH + GAP);
	}

	private int rowAt(double mouseX, double mouseY) {
		if (mouseX < left || mouseX >= left + listW) {
			return -1;
		}
		for (int i = 0; i < CHAPTERS.size(); i++) {
			if (mouseY >= rowTop(i) && mouseY < rowTop(i) + rowH) {
				return i;
			}
		}
		return -1;
	}

	private void drawRow(GuiGraphicsExtractor g, JournalChapter one, int y, JournalState state, boolean hovered) {
		Visibility visibility = visibility(one);
		Font font = screen.getFont();
		int textX = left + 23;
		int iconY = y + (rowH - 16) / 2;
		g.fill(left, y, left + listW, y + rowH, visibility == Visibility.OPEN ? GuiStyle.CARD : GuiStyle.SLOT);
		if (visibility == Visibility.HIDDEN) {
			g.text(font, FOG, left + (listW - font.width(FOG)) / 2, y + (rowH - 8) / 2, GuiStyle.TEXT_DIM, false);
			return;
		}
		if (hovered) {
			g.fill(left, y, left + listW, y + rowH, GuiStyle.HOVER_WASH);
		}
		g.item(JournalLines.icon(one.icon()), left + 4, iconY);
		if (visibility == Visibility.NEXT) {
			g.fill(left + 3, iconY - 1, left + 21, iconY + 17, SILHOUETTE_WASH);
		}
		boolean counted = visibility == Visibility.OPEN;
		JournalText title = JournalText.fit(font, Component.translatable(one.titleKey()), listW - 26, 2);
		int textY = y + (rowH - title.height() - (counted ? 9 : 0)) / 2 + 1;
		title.draw(g, font, textX, textY, GuiStyle.TEXT);
		if (counted) {
			g.text(font, state.closedItems(one) + "/" + one.items().size(), textX, textY + title.height(),
					GuiStyle.TEXT_DIM, false);
			if (state.isClosed(one)) {
				JournalCard.tick(g, left + listW - 12, textY + title.height() - 1);
			}
		}
		if (one == chapter) {
			g.outline(left, y, listW, rowH, GuiStyle.CARD_OPEN_EDGE);
		}
	}

	// --- The chosen chapter -------------------------------------------------------------------------

	private int contentLeft() {
		return left + listW + 6;
	}

	private void drawChapter(GuiGraphicsExtractor g, JournalState state) {
		Font font = screen.getFont();
		int x = contentLeft();
		int width = right - x;
		JournalText.fit(font, Component.translatable(chapter.titleKey()), width, 1)
				.draw(g, font, x, top + 1, GuiStyle.CARD_OPEN_EDGE);
		JournalText.fit(font, underTitle(state), width, GOAL_LINES).draw(g, font, x, top + GOAL_TOP, GuiStyle.TEXT);
		boolean open = visibility(chapter) == Visibility.OPEN;
		List<Node> nodes = nodes();
		for (int i = 1; i < nodes.size(); i++) {
			drawLink(g, nodes.get(i - 1), nodes.get(i), state);
		}
		for (Node node : nodes) {
			drawNode(g, node, state, open);
		}
		if (!open) {
			JournalText.fit(font, Component.translatable(chapter.goalKey()), width, 3)
					.draw(g, font, x, top + CARD_TOP, GuiStyle.TEXT_DIM);
		}
	}

	/** The line under the name: the goal, what a closed chapter gave, or what opens the next one. */
	private Component underTitle(JournalState state) {
		if (visibility(chapter) == Visibility.NEXT) {
			JournalChapter before = CHAPTERS.get(CHAPTERS.indexOf(chapter) - 1);
			return Component.translatable("gui.alaindustrial.journal.opens_after",
					Component.translatable(before.titleKey()));
		}
		if (chapter.reward().isEmpty() || !state.isClosed(chapter)) {
			return Component.translatable(chapter.goalKey());
		}
		return Component.translatable("gui.alaindustrial.journal.rewarded", JournalLines.reward(chapter.reward()));
	}

	/** Where the items stand: all of them, or the milestones alone while the chapter is the next one. */
	private List<Node> nodes() {
		List<JournalItem> items = visibility(chapter) == Visibility.OPEN ? chapter.items() : chapter.milestones();
		int width = right - contentLeft() - 2 * FRAME;
		int squares = items.stream().mapToInt(JournalPage::size).sum();
		int link = items.size() < 2 ? 0 : Math.min(MAX_LINK, (width - squares) / (items.size() - 1));
		int x = contentLeft() + FRAME;
		List<Node> nodes = new ArrayList<>();
		for (JournalItem one : items) {
			int size = size(one);
			nodes.add(new Node(one, x, top + TRAIL_TOP + (MILESTONE_SIZE - size) / 2, size));
			x += size + link;
		}
		return nodes;
	}

	private static int size(JournalItem item) {
		return item.role() == JournalRole.MILESTONE ? MILESTONE_SIZE : STEP_SIZE;
	}

	/** The line between two neighbours: green behind what is done, broken before an optional item. */
	private static void drawLink(GuiGraphicsExtractor g, Node from, Node to, JournalState state) {
		int y = from.y() + from.size() / 2 - 1;
		int colour = state.isClosed(from.item()) ? GuiStyle.STATUS_GOOD_TICK : GuiStyle.SLOT;
		boolean broken = to.item().role() == JournalRole.OPTIONAL;
		for (int x = from.x() + from.size(); x < to.x(); x += 4) {
			g.fill(x, y, Math.min(to.x(), x + (broken ? 2 : 4)), y + 2, colour);
		}
	}

	private void drawNode(GuiGraphicsExtractor g, Node node, JournalState state, boolean open) {
		int x = node.x();
		int y = node.y();
		int size = node.size();
		boolean done = state.isClosed(node.item());
		boolean milestone = node.item().role() == JournalRole.MILESTONE;
		g.fill(x, y, x + size, y + size, done ? GuiStyle.STATUS_GOOD_TICK
				: milestone ? GuiStyle.COPPER : GuiStyle.SLOT_EDGE);
		int edge = milestone ? 2 : 1;
		g.fill(x + edge, y + edge, x + size - edge, y + size - edge, GuiStyle.SLOT);
		int inset = (size - 16) / 2;
		g.item(JournalLines.icon(node.item().icon()), x + inset, y + inset);
		if (!open) {
			g.fill(x + edge, y + edge, x + size - edge, y + size - edge, SILHOUETTE_WASH);
		}
		if (done) {
			JournalCard.tick(g, x + size - 8, y + size - 8);
		}
		if (node.item().equals(item)) {
			g.outline(x - FRAME, y - FRAME, size + 2 * FRAME, size + 2 * FRAME, GuiStyle.TEXT);
		}
	}
}
