package dev.alaindustrial.journal;

import org.jspecify.annotations.Nullable;

/**
 * What closing a chapter gives, once per player (MOD-1052).
 *
 * @param item      the full id of the item handed out, or null
 * @param count     how many of it
 * @param fragments Ala-Fragments added to those earned by level
 * @param titleKey  lang key of the profile title it gives, or null
 */
public record JournalReward(@Nullable String item, int count, int fragments, @Nullable String titleKey) {

	/** The first chapter gives nothing: it is closed by reading the book and making a cable. */
	public static final JournalReward NONE = new JournalReward(null, 0, 0, null);

	public static JournalReward item(String item, int count) {
		return new JournalReward(item, count, 0, null);
	}

	public boolean isEmpty() {
		return item == null && fragments == 0 && titleKey == null;
	}
}
