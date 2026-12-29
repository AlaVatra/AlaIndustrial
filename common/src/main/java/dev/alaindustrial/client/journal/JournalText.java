package dev.alaindustrial.client.journal;

import dev.alaindustrial.client.guide.GuideText;
import dev.alaindustrial.client.screen.tabs.PageText;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * A text laid out in a given width and at most so many lines (MOD-1050): a long translation is drawn smaller instead
 * of taking one more line or leaving its frame.
 *
 * @param lines the lines as drawn
 * @param scale their size, 1 being the game's font
 */
public record JournalText(List<FormattedCharSequence> lines, float scale) {

	private static final int LINE_H = 9;
	private static final float SCALE_STEP = 0.1f;

	/** Lays {@code text} out at the largest size that needs no more than {@code maxLines} lines. */
	public static JournalText fit(Font font, Component text, int width, int maxLines) {
		String plain = text.getString();
		int wrap = PageText.wrapWidth(text, width);
		float scale = 1.0f;
		List<FormattedCharSequence> lines = GuideText.split(font, plain, wrap);
		while (lines.size() > maxLines && scale - SCALE_STEP >= PageText.MIN_SCALE - 0.01f) {
			scale -= SCALE_STEP;
			lines = GuideText.split(font, plain, (int) (wrap / scale));
		}
		return new JournalText(lines.size() > maxLines ? lines.subList(0, maxLines) : lines, scale);
	}

	/** The height it takes, in GUI pixels. */
	public int height() {
		return (int) Math.ceil(lines.size() * LINE_H * scale);
	}

	/** Draws it with its top-left corner at {@code x}, {@code y}. */
	public void draw(GuiGraphicsExtractor graphics, Font font, int x, int y, int colour) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		for (int i = 0; i < lines.size(); i++) {
			graphics.text(font, lines.get(i), 0, i * LINE_H, colour, false);
		}
		graphics.pose().popMatrix();
	}
}
