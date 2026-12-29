package dev.alaindustrial.journal;

import java.util.List;
import java.util.Objects;

/**
 * One chapter of the Engineer's Journal: a stage of the game (MOD-1049).
 *
 * @param id     what the player's progress stores
 * @param icon   the full id of the item drawn as its icon
 * @param items  its items in reading order
 * @param reward what closing it gives
 */
public record JournalChapter(String id, String icon, List<JournalItem> items, JournalReward reward) {

	public JournalChapter {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(icon, "icon");
		Objects.requireNonNull(reward, "reward");
		items = List.copyOf(items);
	}

	/** The items that close the chapter. */
	public List<JournalItem> milestones() {
		return items.stream().filter(item -> item.role() == JournalRole.MILESTONE).toList();
	}

	private String key(String field) {
		return "journal.alaindustrial." + id + "." + field;
	}

	/** Lang key of the chapter's name. */
	public String titleKey() {
		return key("title");
	}

	/** Lang key of the chapter's goal in one line. */
	public String goalKey() {
		return key("goal");
	}

	/** Lang key of the "Next" line once every chapter is closed; only the last chapter has this text. */
	public String nextKey() {
		return key("next");
	}
}
