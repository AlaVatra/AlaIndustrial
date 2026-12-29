package dev.alaindustrial.journal;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One item of a chapter of the Engineer's Journal (MOD-1049). Minecraft-free: ids are plain strings.
 *
 * @param chapter      the id of the chapter it belongs to
 * @param id           unique across the whole journal; what the player's progress stores
 * @param icon         the full id of the item drawn as its icon
 * @param role         what closing it means for the chapter
 * @param advancements the mod's advancements (paths, without the namespace); any one of them closes the item
 * @param choice       whether the card offers several ways to do it
 * @param hasWhere     whether the card has a "where to find it" line ({@link #whereKey()})
 * @param guide        the guide book's page about it
 * @param blueprint    the id of the blueprint about it, or null
 */
public record JournalItem(String chapter, String id, String icon, JournalRole role, List<String> advancements,
		boolean choice, boolean hasWhere, GuideLink guide, @Nullable String blueprint) {

	/** A page of the guide book: the tab's id and the entry's id, as {@code GuideContent} names them. */
	public record GuideLink(String tab, String entry) {
	}

	public JournalItem {
		Objects.requireNonNull(chapter, "chapter");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(icon, "icon");
		Objects.requireNonNull(role, "role");
		Objects.requireNonNull(guide, "guide");
		advancements = List.copyOf(advancements);
		if (advancements.isEmpty()) {
			throw new IllegalArgumentException("journal item " + id + " can never be closed: it names no advancement");
		}
	}

	private String key(String field) {
		return "journal.alaindustrial." + chapter + "." + id + "." + field;
	}

	/** Lang key of the item's name. */
	public String titleKey() {
		return key("title");
	}

	/** Lang key of what to do. */
	public String doKey() {
		return key("do");
	}

	/** Lang key of why it is worth doing. */
	public String whyKey() {
		return key("why");
	}

	/** Lang key of where to find it; exists only when {@link #hasWhere()}. */
	public String whereKey() {
		return key("where");
	}
}
