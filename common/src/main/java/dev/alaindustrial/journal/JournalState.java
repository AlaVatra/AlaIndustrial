package dev.alaindustrial.journal;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * How far one player is in the Engineer's Journal (MOD-1049): the closed items and the closed chapters, by id.
 * Minecraft-free and immutable; the saved and synced form is {@link JournalProgress}.
 *
 * <p>A closed chapter is also a paid one: its reward is handed out in the same step that records it here, so this
 * record is what keeps a reward from being paid twice. Ids this build does not know, from a world a newer build has
 * played, are kept as they are and answer nothing.
 */
public record JournalState(Set<String> items, Set<String> chapters) {

	/** Nothing closed yet. */
	public static final JournalState EMPTY = new JournalState(Set.of(), Set.of());

	public JournalState {
		items = Collections.unmodifiableSet(new LinkedHashSet<>(items));
		chapters = Collections.unmodifiableSet(new LinkedHashSet<>(chapters));
	}

	public boolean isClosed(JournalItem item) {
		return items.contains(item.id());
	}

	public boolean isClosed(JournalChapter chapter) {
		return chapters.contains(chapter.id());
	}

	/** How many of the chapter's items are closed. */
	public int closedItems(JournalChapter chapter) {
		return (int) chapter.items().stream().filter(this::isClosed).count();
	}

	/** Ala-Fragments the closed chapters gave (MOD-1052), on top of those earned by level. */
	public int fragments() {
		return JournalManifest.CHAPTERS.stream().filter(this::isClosed)
				.mapToInt(chapter -> chapter.reward().fragments()).sum();
	}

	/** This state with more closed; nothing already closed is ever reopened. */
	JournalState with(Collection<String> moreItems, Collection<String> moreChapters) {
		Set<String> allItems = new LinkedHashSet<>(items);
		allItems.addAll(moreItems);
		Set<String> allChapters = new LinkedHashSet<>(chapters);
		allChapters.addAll(moreChapters);
		return new JournalState(allItems, allChapters);
	}
}
