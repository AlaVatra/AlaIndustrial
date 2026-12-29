package dev.alaindustrial.journal;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * The rules of the Engineer's Journal (MOD-1049), Minecraft-free. The server alone applies {@link #advance}; the client
 * reads the resulting {@link JournalState} and asks only what to show.
 */
public final class JournalRules {

	/** How much of a chapter the journal shows. */
	public enum Visibility {
		/** Closed, or the one being worked on: shown whole. */
		OPEN,
		/** The one after it: its name and milestones only. */
		NEXT,
		/** Further away: fog. */
		HIDDEN
	}

	/** The new state, and the chapters this very step closed, in order: exactly those to pay a reward for. */
	public record Advance(JournalState state, List<JournalChapter> closed) {
	}

	private JournalRules() {
	}

	/**
	 * Credits what the player has earned. Any item with an earned advancement closes, in a chapter not yet open too.
	 * Chapters close in order: one closes when the chapter before it is closed and all its own milestones are, so
	 * milestones done ahead of time close several chapters in one step.
	 *
	 * @param earned whether the player has the mod's advancement with this path
	 */
	public static Advance advance(List<JournalChapter> chapters, JournalState state, Predicate<String> earned) {
		List<String> items = new ArrayList<>();
		for (JournalChapter chapter : chapters) {
			for (JournalItem item : chapter.items()) {
				if (!state.isClosed(item) && item.advancements().stream().anyMatch(earned)) {
					items.add(item.id());
				}
			}
		}
		JournalState credited = state.with(items, List.of());
		List<JournalChapter> closed = new ArrayList<>();
		for (JournalChapter chapter : chapters) {
			if (credited.isClosed(chapter)) {
				continue;
			}
			if (!chapter.milestones().stream().allMatch(credited::isClosed)) {
				break;
			}
			closed.add(chapter);
		}
		return new Advance(credited.with(List.of(), closed.stream().map(JournalChapter::id).toList()), closed);
	}

	/** What the journal shows of {@code chapter}, one of {@code chapters}, to a player this far. */
	public static Visibility visibility(List<JournalChapter> chapters, JournalState state, JournalChapter chapter) {
		if (state.isClosed(chapter)) {
			return Visibility.OPEN;
		}
		List<JournalChapter> ahead = chapters.stream().filter(other -> !state.isClosed(other)).toList();
		return switch (ahead.indexOf(chapter)) {
			case 0 -> Visibility.OPEN;
			case 1 -> Visibility.NEXT;
			default -> Visibility.HIDDEN;
		};
	}

	/** The chapter being worked on, or null once all are closed. */
	public static @Nullable JournalChapter openChapter(List<JournalChapter> chapters, JournalState state) {
		return chapters.stream().filter(chapter -> !state.isClosed(chapter)).findFirst().orElse(null);
	}

	/** The nearest milestone (MOD-1053): the first one still open in {@link #openChapter}, or null. */
	public static @Nullable JournalItem nextStep(List<JournalChapter> chapters, JournalState state) {
		JournalChapter open = openChapter(chapters, state);
		return open == null ? null
				: open.milestones().stream().filter(item -> !state.isClosed(item)).findFirst().orElse(null);
	}
}
