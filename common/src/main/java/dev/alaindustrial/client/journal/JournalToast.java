package dev.alaindustrial.client.journal;

import dev.alaindustrial.client.screen.GuiStyle;
import dev.alaindustrial.journal.JournalChapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * A chapter of the Engineer's Journal has been closed (MOD-1053): two short lines in the size and for the time of an
 * advancement's toast. The reward and the next step are told by the journal itself. Only chapters get one: an item is
 * closed by an advancement, which has the game's own toast. Silent, like the rest of the journal.
 */
public final class JournalToast implements Toast {

	public static final String HEADER_KEY = "gui.alaindustrial.journal.closed";
	private static final int ICON = 8;
	private static final int TEXT_X = 30;
	private static final int HEADER_Y = 7;
	private static final int TITLE_Y = 18;
	private static final int PAD = 6;
	/** The room for a line of text. */
	public static final int TEXT_WIDTH = DEFAULT_WIDTH - TEXT_X - PAD;
	private static final double SHOWN_MILLIS = 5_000;

	private final ItemStack icon;
	private final JournalText header;
	private final JournalText title;
	private Visibility wanted = Visibility.SHOW;

	public JournalToast(JournalChapter chapter) {
		Font font = Minecraft.getInstance().font;
		this.icon = JournalLines.icon(chapter.icon());
		this.header = JournalText.fit(font, Component.translatable(HEADER_KEY), TEXT_WIDTH, 1);
		this.title = JournalText.fit(font, Component.translatable(chapter.titleKey()), TEXT_WIDTH, 1);
	}

	@Override
	public Visibility getWantedVisibility() {
		return wanted;
	}

	@Override
	public void update(ToastManager manager, long shownMillis) {
		wanted = shownMillis >= SHOWN_MILLIS * manager.getNotificationDisplayTimeMultiplier()
				? Visibility.HIDE : Visibility.SHOW;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, Font font, long shownMillis) {
		graphics.fill(0, 0, width(), height(), GuiStyle.HEADER_BAR);
		graphics.outline(0, 0, width(), height(), GuiStyle.COPPER);
		graphics.item(icon, ICON, ICON);
		header.draw(graphics, font, TEXT_X, HEADER_Y, GuiStyle.COPPER);
		title.draw(graphics, font, TEXT_X, TITLE_Y, GuiStyle.HEADER_TEXT);
	}
}
